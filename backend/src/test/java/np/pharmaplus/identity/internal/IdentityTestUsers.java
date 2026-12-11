package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.AccessScope;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Locale;
import java.util.UUID;

/**
 * Real users for other modules' tests (overrides need a real supervisor with a password).
 * Lives in identity.internal so it can use the package-private repositories; exposes only ids and usernames.
 * Not a bean (no component-scan side effects): {@code new IdentityTestUsers(applicationContext)}.
 */
public final class IdentityTestUsers {

    public static final String PASSWORD = "Test-User-Pass-1";

    public record TestUser(long id, String username) {}

    private final AppUserRepository users;
    private final RoleRepository roles;
    private final UserRoleScopeRepository grants;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;

    public IdentityTestUsers(ApplicationContext context) {
        this.users = context.getBean(AppUserRepository.class);
        this.roles = context.getBean(RoleRepository.class);
        this.grants = context.getBean(UserRoleScopeRepository.class);
        this.encoder = context.getBean(PasswordEncoder.class);
        this.jdbc = context.getBean(JdbcTemplate.class);
    }

    /** An active user with one role at one scope, password {@link #PASSWORD}, no forced password change. */
    public TestUser create(String prefix, String roleCode, AccessScope scope) {
        String username = prefix + "." + UUID.randomUUID().toString().substring(0, 8).toLowerCase(Locale.ROOT);
        AppUser user = users.saveAndFlush(new AppUser(username, "Test User", encoder.encode(PASSWORD)));
        grants.saveAndFlush(new UserRoleScope(user, roles.findByCode(roleCode).orElseThrow(), scope));
        jdbc.update("UPDATE app_user SET must_change_password = 0 WHERE id = ?", user.getId());
        return new TestUser(user.getId(), user.getUsername());
    }
}