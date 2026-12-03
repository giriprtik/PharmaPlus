package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.api.ScopeAccess;
import np.pharmaplus.identity.api.ScopeTarget;
import np.pharmaplus.identity.api.UserDtos.GrantView;
import np.pharmaplus.identity.api.UserDtos.UserDetail;
import np.pharmaplus.identity.api.UserDtos.UserSummary;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.error.CommonErrors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * User administration (ADR-017). This file: who can SEE whom (R1).
 * A user is visible when the reader holds identity.user.read at GLOBAL, or at a scope that contains
 * at least one of the user's active grants (MANAGE mode: the reader's scope is at or above the grant).
 */
@Service
class UserAdminService {

    static final String USER_READ = "identity.user.read";

    private final AppUserRepository users;
    private final UserRoleScopeRepository grants;
    private final OrganizationHierarchy hierarchy;
    private final Clock clock;

    UserAdminService(AppUserRepository users, UserRoleScopeRepository grants,
                     OrganizationHierarchy hierarchy, Clock clock) {
        this.users = users;
        this.grants = grants;
        this.hierarchy = hierarchy;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    List<UserSummary> listVisible(PharmaUserPrincipal reader) {
        Map<Long, List<UserRoleScope>> grantsByUser = grants.findAllActiveWithRoles().stream()
                .collect(Collectors.groupingBy(g -> g.getUser().getId()));
        Scopes scopes = new Scopes(reader.scopesFor(USER_READ));
        return users.findAllByOrderByUsernameAsc().stream()
                .filter(u -> scopes.canSee(grantsByUser.getOrDefault(u.getId(), List.of())))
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
        List<GrantView> views = active.stream()
                .map(g -> new GrantView(g.getId(), g.getRole().getCode(), g.scope()))
                .toList();
        return new UserDetail(summary(user), views);
    }

    private UserSummary summary(AppUser u) {
        return new UserSummary(u.getId(), u.getUsername(), u.getDisplayName(), u.getEmail(),
                u.isActive(), u.isLocked(clock.instant()), u.isMustChangePassword(), u.getLastLoginAt());
    }

    private static BusinessException notFound() {
        return new BusinessException(CommonErrors.NOT_FOUND, "User not found.");
    }

    /** The reader's scopes, with a per-request cache of grant → organization chain lookups. */
    private final class Scopes {
        private final Set<AccessScope> readerScopes;
        private final Map<AccessScope, Optional<ScopeTarget>> targets = new HashMap<>();

        Scopes(Set<AccessScope> readerScopes) {
            this.readerScopes = readerScopes;
        }

        boolean canSee(Collection<UserRoleScope> userGrants) {
            if (readerScopes.contains(AccessScope.global())) {
                return true;                         // GLOBAL sees everyone, incl. users without grants
            }
            for (UserRoleScope grant : userGrants) {
                AccessScope scope = grant.scope();
                if (scope.level() == AccessScope.Level.GLOBAL) {
                    continue;                        // only a GLOBAL reader may see GLOBAL users
                }
                Optional<ScopeTarget> target = targets.computeIfAbsent(scope, hierarchy::targetOf);
                if (target.isPresent()
                        && ScopeAccess.covers(readerScopes, target.get(), ScopeAccess.Mode.MANAGE, hierarchy)) {
                    return true;
                }
            }
            return false;
        }
    }
}