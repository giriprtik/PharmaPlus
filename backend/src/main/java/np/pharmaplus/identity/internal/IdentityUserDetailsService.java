package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Loads a user for login: who they are, their status, and every permission with its scopes.
 * Spring Security calls this; nothing else should.
 *
 * Two queries per login: the user, then ALL active grants + roles + permissions (one join fetch).
 */
@Service
class IdentityUserDetailsService implements UserDetailsService {

    private final AppUserRepository users;
    private final UserRoleScopeRepository grants;
    private final Clock clock;

    IdentityUserDetailsService(AppUserRepository users, UserRoleScopeRepository grants, Clock clock) {
        this.users = users;
        this.grants = grants;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String rawUsername) throws UsernameNotFoundException {
        String username;
        try {
            username = AppUser.normalizeUsername(rawUsername);   // the SAME rule used when creating users
        } catch (IllegalArgumentException invalidFormat) {
            throw new UsernameNotFoundException("User not found");   // never say WHY: don't help guessers
        }

        AppUser user = users.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        Map<String, Set<AccessScope>> scopesByPermission = new HashMap<>();
        for (UserRoleScope grant : grants.findActiveGrantsWithPermissions(user.getId())) {
            AccessScope scope = grant.scope();
            for (String permission : grant.getRole().permissionCodes()) {
                scopesByPermission.computeIfAbsent(permission, p -> new HashSet<>()).add(scope);
            }
        }

        return new PharmaUserPrincipal(
                user.getId(), user.getUsername(), user.getDisplayName(), user.getPasswordHash(),
                user.isActive(), user.isLocked(clock.instant()), user.isMustChangePassword(),
                scopesByPermission);
    }
}