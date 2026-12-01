package np.pharmaplus.identity.api;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The logged-in user, as Spring Security sees them for the whole session  (~ a ClaimsPrincipal).
 *
 * Holds WHAT the user may do (authorities = permission codes) and WHERE (scopes per permission).
 * Stored inside the session row in SQL Server (Java serialization), so:
 *  - every field must be Serializable and small;
 *  - changing this class can make existing sessions unreadable: clear SPRING_SESSION on deploy
 *    when it changes (see docs, "Before you change it").
 *
 * Immutable except the password hash, which Spring erases right after a successful login.
 */
public final class PharmaUserPrincipal implements UserDetails, CredentialsContainer {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long userId;
    private final String username;
    private final String displayName;
    private String passwordHash;                       // erased after authentication
    private final boolean active;
    private final boolean locked;
    private final boolean mustChangePassword;
    private final Map<String, Set<AccessScope>> scopesByPermission;
    private final Set<GrantedAuthority> authorities;

    public PharmaUserPrincipal(Long userId, String username, String displayName, String passwordHash,
                               boolean active, boolean locked, boolean mustChangePassword,
                               Map<String, Set<AccessScope>> scopesByPermission) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.username = Objects.requireNonNull(username, "username");
        this.displayName = displayName;
        this.passwordHash = passwordHash;
        this.active = active;
        this.locked = locked;
        this.mustChangePassword = mustChangePassword;
        // Deep, immutable copies (JDK immutable collections are Serializable).
        this.scopesByPermission = scopesByPermission.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> Set.copyOf(e.getValue())));
        // Authorities are the permission codes, used by @PreAuthorize("hasAuthority('organization.read')").
        this.authorities = this.scopesByPermission.keySet().stream()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Where the user holds this permission. Empty set = not at all. */
    public Set<AccessScope> scopesFor(String permission) {
        return scopesByPermission.getOrDefault(permission, Set.of());
    }

    public boolean hasPermission(String permission) {
        return scopesByPermission.containsKey(permission);
    }

    /** Every permission with its scopes (immutable). Used by GET /auth/me. */
    public Map<String, Set<AccessScope>> permissions() {
        return scopesByPermission;
    }

    public Long getUserId()              { return userId; }
    public String getDisplayName()       { return displayName; }
    public boolean isMustChangePassword() { return mustChangePassword; }

    // ---- UserDetails ---------------------------------------------------------

    @Override public Set<GrantedAuthority> getAuthorities() { return authorities; }
    @Override public String getPassword()                   { return passwordHash; }
    @Override public String getUsername()                   { return username; }
    @Override public boolean isAccountNonExpired()          { return true; }
    @Override public boolean isAccountNonLocked()           { return !locked; }
    @Override public boolean isCredentialsNonExpired()      { return true; }
    @Override public boolean isEnabled()                    { return active; }

    /** Called by Spring right after a successful login: the hash never sits in the session. */
    @Override
    public void eraseCredentials() {
        this.passwordHash = null;
    }

    /** Equality by username: lets Spring match sessions to a user (e.g. "log this user out everywhere"). */
    @Override
    public boolean equals(Object o) {
        return o instanceof PharmaUserPrincipal other && username.equals(other.username);
    }

    @Override
    public int hashCode() {
        return username.hashCode();
    }

    /** Never includes the password hash, so it's safe if a principal ever ends up in a log line. */
    @Override
    public String toString() {
        return "PharmaUserPrincipal[userId=" + userId + ", username=" + username + "]";
    }
}