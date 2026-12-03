package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.IdentityErrors;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.api.ScopeAccess;
import np.pharmaplus.identity.api.ScopeTarget;
import np.pharmaplus.identity.api.UserDtos.CreateUserRequest;
import np.pharmaplus.identity.api.UserDtos.GrantRequest;
import np.pharmaplus.identity.api.UserDtos.GrantView;
import np.pharmaplus.identity.api.UserDtos.UserDetail;
import np.pharmaplus.identity.api.UserDtos.UserSummary;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.error.CommonErrors;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import np.pharmaplus.identity.api.UserDtos.UpdateProfileRequest;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import java.util.LinkedHashMap;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * User administration (ADR-017). Read side (R1) and create / grant / revoke (R2-R4, R6-R8).
 * Every "inside your scope" question goes through Scopes, which reuses ScopeAccess (MANAGE mode).
 */
@Service
class UserAdminService {

    static final String USER_READ = "identity.user.read";
    static final String USER_MANAGE = "identity.user.manage";
    static final String SYSTEM_ADMIN = "SYSTEM_ADMIN";

    private final AppUserRepository users;
    private final UserRoleScopeRepository grants;
    private final RoleRepository roles;
    private final OrganizationHierarchy hierarchy;
    private final PasswordPolicy policy;
    private final PasswordEncoder encoder;
    private final UserSessions sessions;
    private final Clock clock;
    private final AuditLog audit;

    UserAdminService(AppUserRepository users, UserRoleScopeRepository grants, RoleRepository roles,
                     OrganizationHierarchy hierarchy, PasswordPolicy policy, PasswordEncoder encoder,
                     UserSessions sessions, Clock clock, AuditLog audit) {
        this.users = users;
        this.grants = grants;
        this.roles = roles;
        this.hierarchy = hierarchy;
        this.policy = policy;
        this.encoder = encoder;
        this.sessions = sessions;
        this.clock = clock;
        this.audit = audit;
    }

    // ---- read (R1) -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    List<UserSummary> listVisible(PharmaUserPrincipal reader) {
        Map<Long, List<UserRoleScope>> grantsByUser = grants.findAllActiveWithRoles().stream()
                .collect(Collectors.groupingBy(g -> g.getUser().getId()));
        Scopes readable = new Scopes(reader.scopesFor(USER_READ));
        return users.findAllByOrderByUsernameAsc().stream()
                .filter(u -> readable.canSee(grantsByUser.getOrDefault(u.getId(), List.of())))
                .map(this::summary)
                .toList();
    }

    @Transactional(readOnly = true)
    UserDetail get(PharmaUserPrincipal reader, Long userId) {
        AppUser user = users.findById(userId).orElseThrow(UserAdminService::notFound);
        List<UserRoleScope> active = grants.findActiveGrantsWithPermissions(userId);
        if (!new Scopes(reader.scopesFor(USER_READ)).canSee(active)) {
            throw notFound();                       // never reveal that an invisible user exists
        }
        return detail(user, active);
    }

    // ---- create (R2, R3) --------------------------------------------------------------------

    @Transactional
    UserDetail create(PharmaUserPrincipal actor, CreateUserRequest request) {
        String username = normalize(request.username());
        if (users.existsByUsername(username)) {
            throw new BusinessException(IdentityErrors.DUPLICATE_USERNAME, "This username is already taken.");
        }
        Scopes manage = new Scopes(actor.scopesFor(USER_MANAGE));
        if (!manage.isGlobal() && request.grants().isEmpty()) {
            throw new BusinessException(IdentityErrors.GRANT_REQUIRED, "Give the new user at least one role inside your scope.");
        }
        List<Role> rolesToGrant = new ArrayList<>();
        for (GrantRequest grant : request.grants()) {
            rolesToGrant.add(authorizeGrant(actor, manage, grant));
        }
        policy.check(request.temporaryPassword(), username, null);

        AppUser user = new AppUser(username, request.displayName(), encoder.encode(request.temporaryPassword()));
        user.updateProfile(request.displayName(), request.email());
        user = users.saveAndFlush(user);                       // mustChangePassword = true for new users
        for (int i = 0; i < rolesToGrant.size(); i++) {
            grants.saveAndFlush(new UserRoleScope(user, rolesToGrant.get(i), request.grants().get(i).scope()));
        }
        audit.record(AuditEvent.of(AuditAction.USER_CREATED).entity("AppUser", user.getId())
                .after(profileFields(user)));
        for (int i = 0; i < rolesToGrant.size(); i++) {
            audit.record(AuditEvent.of(AuditAction.ROLE_GRANTED).entity("AppUser", user.getId())
                    .after(grantFields(rolesToGrant.get(i).getCode(), request.grants().get(i).scope())));
        }
        return detail(user, grants.findActiveGrantsWithPermissions(user.getId()));
    }

    // ---- grant (R3, R8) ---------------------------------------------------------------------

    @Transactional
    GrantView grant(PharmaUserPrincipal actor, Long userId, GrantRequest request) {
        AppUser user = users.findById(userId).orElseThrow(UserAdminService::notFound);
        List<UserRoleScope> active = grants.findActiveGrantsWithPermissions(userId);
        Scopes manage = new Scopes(actor.scopesFor(USER_MANAGE));
        if (!manage.canSee(active)) {
            throw notFound();
        }
        Role role = authorizeGrant(actor, manage, request);
        boolean duplicate = active.stream()
                .anyMatch(g -> g.getRole().getCode().equals(role.getCode()) && g.scope().equals(request.scope()));
        if (duplicate) {
            throw new BusinessException(IdentityErrors.DUPLICATE_GRANT, "The user already has this role here.");
        }
        UserRoleScope saved = grants.saveAndFlush(new UserRoleScope(user, role, request.scope()));
        sessions.endAllSessions(user.getUsername());          // R8: new permissions apply at next login
        audit.record(AuditEvent.of(AuditAction.ROLE_GRANTED).entity("AppUser", user.getId())
                .after(grantFields(role.getCode(), saved.scope())));
        return new GrantView(saved.getId(), role.getCode(), saved.scope(), hierarchy.describe(saved.scope()).orElse(null));
    }

    // ---- revoke (R4, R6, R7, R8) ------------------------------------------------------------

    @Transactional
    void revoke(PharmaUserPrincipal actor, Long userId, Long grantId) {
        if (actor.getUserId().equals(userId)) {
            throw new BusinessException(IdentityErrors.SELF_CHANGE_NOT_ALLOWED, "You cannot change your own access.");
        }
        AppUser user = users.findById(userId).orElseThrow(UserAdminService::notFound);
        UserRoleScope grant = grants.findActiveGrantsWithPermissions(userId).stream()
                .filter(g -> g.getId().equals(grantId))
                .findFirst()
                .orElseThrow(UserAdminService::notFound);
        if (!new Scopes(actor.scopesFor(USER_MANAGE)).covers(grant.scope())) {
            throw new BusinessException(CommonErrors.ACCESS_DENIED, "You cannot change access at this scope.");
        }
        if (isGlobalAdminGrant(grant) && user.isActive() && grants.countOtherActiveGlobalAdmins(userId) == 0) {
            throw new BusinessException(IdentityErrors.LAST_ADMIN, "At least one active global administrator must remain.");
        }
        grant.revoke(actor.getUsername(), clock.instant());
        grants.saveAndFlush(grant);
        sessions.endAllSessions(user.getUsername());          // R8: takes effect immediately
        audit.record(AuditEvent.of(AuditAction.ROLE_REVOKED).entity("AppUser", user.getId())
                .before(grantFields(grant.getRole().getCode(), grant.scope())));
    }

    // ---- profile and admin actions (R5-R8) -----------------------------------------------

    @Transactional
    UserDetail updateProfile(PharmaUserPrincipal actor, Long userId, UpdateProfileRequest request) {
        Managed target = manageable(actor, userId);
        target.user().assertVersion(request.version());
        Map<String, Object> before = profileFields(target.user());
        target.user().updateProfile(request.displayName(), request.email());
        AppUser saved = users.saveAndFlush(target.user());
        audit.record(AuditEvent.of(AuditAction.USER_PROFILE_UPDATED).entity("AppUser", saved.getId())
                .before(before).after(profileFields(saved)));
        return detail(saved, target.grants());
    }

    @Transactional
    void resetPassword(PharmaUserPrincipal actor, Long userId, String temporaryPassword) {
        notSelf(actor, userId);
        AppUser user = manageable(actor, userId).user();
        policy.check(temporaryPassword, user.getUsername(), user.getPasswordHash());
        user.resetPassword(encoder.encode(temporaryPassword));   // must change at next login
        user.unlock();                                           // a reset also lifts a lockout
        users.saveAndFlush(user);
        sessions.endAllSessions(user.getUsername());
        audit.record(AuditEvent.of(AuditAction.USER_PASSWORD_RESET).entity("AppUser", user.getId()));
    }

    @Transactional
    void unlock(PharmaUserPrincipal actor, Long userId) {
        AppUser user = manageable(actor, userId).user();
        user.unlock();
        users.saveAndFlush(user);
        audit.record(AuditEvent.of(AuditAction.USER_UNLOCKED).entity("AppUser", user.getId()));
    }

    @Transactional
    void deactivate(PharmaUserPrincipal actor, Long userId) {
        notSelf(actor, userId);
        Managed target = manageable(actor, userId);
        boolean globalAdmin = target.grants().stream().anyMatch(UserAdminService::isGlobalAdminGrant);
        if (globalAdmin && grants.countOtherActiveGlobalAdmins(userId) == 0) {
            throw new BusinessException(IdentityErrors.LAST_ADMIN, "At least one active global administrator must remain.");
        }
        target.user().deactivate();
        users.saveAndFlush(target.user());
        sessions.endAllSessions(target.user().getUsername());
        audit.record(AuditEvent.of(AuditAction.USER_DEACTIVATED).entity("AppUser", target.user().getId()));
    }

    @Transactional
    void activate(PharmaUserPrincipal actor, Long userId) {
        AppUser user = manageable(actor, userId).user();
        user.activate();
        users.saveAndFlush(user);
        audit.record(AuditEvent.of(AuditAction.USER_ACTIVATED).entity("AppUser", user.getId()));
    }

    /** A user and their active grants, after R1 (visible) and R5 (all grants inside my manage scope). */
    private record Managed(AppUser user, List<UserRoleScope> grants) {
    }

    private Managed manageable(PharmaUserPrincipal actor, Long userId) {
        AppUser user = users.findById(userId).orElseThrow(UserAdminService::notFound);
        List<UserRoleScope> active = grants.findActiveGrantsWithPermissions(userId);
        Scopes manage = new Scopes(actor.scopesFor(USER_MANAGE));
        if (!manage.canSee(active)) {
            throw notFound();
        }
        if (!manage.coversAll(active)) {
            throw new BusinessException(CommonErrors.ACCESS_DENIED,
                    "This user also works outside your scope. Ask a higher-level administrator.");
        }
        return new Managed(user, active);
    }

    private static void notSelf(PharmaUserPrincipal actor, Long userId) {
        if (actor.getUserId().equals(userId)) {
            throw new BusinessException(IdentityErrors.SELF_CHANGE_NOT_ALLOWED, "You cannot do this to your own account.");
        }
    }

    // ---- rules --------------------------------------------------------------------------------

    /** R3: inside my manage scope, and I hold every permission of the role there. Returns the role. */
    private Role authorizeGrant(PharmaUserPrincipal actor, Scopes manage, GrantRequest request) {
        Role role = roles.findByCode(request.roleCode())
                .orElseThrow(() -> new BusinessException(IdentityErrors.ROLE_NOT_FOUND, "Unknown role."));
        AccessScope scope = request.scope();
        if (scope.level() != AccessScope.Level.GLOBAL && hierarchy.targetOf(scope).isEmpty()) {
            throw new BusinessException(IdentityErrors.SCOPE_NOT_FOUND, "That company, branch or location does not exist.");
        }
        if (!manage.covers(scope)) {
            throw new BusinessException(CommonErrors.ACCESS_DENIED, "You cannot assign roles at this scope.");
        }
        for (String permission : role.permissionCodes()) {
            if (!new Scopes(actor.scopesFor(permission)).covers(scope)) {
                throw new BusinessException(IdentityErrors.ROLE_EXCEEDS_YOUR_PERMISSIONS,
                        "You cannot assign a role with permissions you do not hold here.",
                        Map.<String, Object>of("permission", permission));
            }
        }
        return role;
    }

    private static boolean isGlobalAdminGrant(UserRoleScope grant) {
        return SYSTEM_ADMIN.equals(grant.getRole().getCode()) && grant.scope().level() == AccessScope.Level.GLOBAL;
    }

    private static String normalize(String raw) {
        try {
            return AppUser.normalizeUsername(raw);
        } catch (IllegalArgumentException invalid) {
            throw new BusinessException(CommonErrors.VALIDATION_FAILED, invalid.getMessage());
        }
    }

    private UserDetail detail(AppUser user, List<UserRoleScope> active) {
        List<GrantView> views = active.stream()
                .map(g -> new GrantView(g.getId(), g.getRole().getCode(), g.scope(), hierarchy.describe(g.scope()).orElse(null)))
                .toList();
        return new UserDetail(summary(user), views);
    }

    private UserSummary summary(AppUser u) {
        return new UserSummary(u.getId(), u.getUsername(), u.getDisplayName(), u.getEmail(),
                u.isActive(), u.isLocked(clock.instant()), u.isMustChangePassword(), u.getLastLoginAt(), u.getVersion());
    }

    /** Profile fields for audit (LinkedHashMap: email may be null, Map.of rejects nulls). Never the hash. */
    private static Map<String, Object> profileFields(AppUser user) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("username", user.getUsername());
        fields.put("displayName", user.getDisplayName());
        fields.put("email", user.getEmail());
        return fields;
    }

    /** Role + where, readable in the audit viewer: "Kathmandu Pharma / Thamel" as well as "BRANCH:3". */
    private Map<String, Object> grantFields(String roleCode, AccessScope scope) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("role", roleCode);
        fields.put("scope", scope.level() == AccessScope.Level.GLOBAL ? "GLOBAL" : scope.level() + ":" + scope.id());
        fields.put("scopeName", hierarchy.describe(scope).orElse(null));
        return fields;
    }

    private static BusinessException notFound() {
        return new BusinessException(CommonErrors.NOT_FOUND, "User not found.");
    }

    /** A set of held scopes for one permission, with a per-call cache of organization chain lookups. */
    private final class Scopes {
        private final Set<AccessScope> held;
        private final Map<AccessScope, Optional<ScopeTarget>> targets = new HashMap<>();

        Scopes(Set<AccessScope> held) {
            this.held = held;
        }

        boolean isGlobal() {
            return held.contains(AccessScope.global());
        }

        /** Is this scope at or below one of mine? GLOBAL is covered only by GLOBAL. */
        boolean covers(AccessScope scope) {
            if (isGlobal()) {
                return true;
            }
            if (scope.level() == AccessScope.Level.GLOBAL) {
                return false;
            }
            return targets.computeIfAbsent(scope, hierarchy::targetOf)
                    .map(target -> ScopeAccess.covers(held, target, ScopeAccess.Mode.MANAGE, hierarchy))
                    .orElse(false);
        }

        /** R1: any of the user's grants inside my scopes (GLOBAL sees everyone). */
        boolean canSee(Collection<UserRoleScope> userGrants) {
            return isGlobal() || userGrants.stream().anyMatch(g -> covers(g.scope()));
        }

        /** R5 (File 5): ALL of the user's grants inside my scopes. */
        boolean coversAll(Collection<UserRoleScope> userGrants) {
            return isGlobal() || (!userGrants.isEmpty() && userGrants.stream().allMatch(g -> covers(g.scope())));
        }
    }
}