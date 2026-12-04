package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.util.List;
import java.util.Map;

/**
 * Creates the first SYSTEM_ADMIN on a fresh installation (no users), from PP_BOOTSTRAP_ADMIN_* variables.
 * The password is temporary: the user must change it at first login. Never logs the password.
 * Fails startup on misconfiguration (half-set variables, weak password, bad username): better than a weak admin.
 */
@Component
class FirstAdminBootstrap implements ApplicationRunner {

    enum Outcome { CREATED, USERS_EXIST, NOT_CONFIGURED, CREATED_ELSEWHERE }

    static final String ADMIN_ROLE = "SYSTEM_ADMIN";

    private static final Logger log = LoggerFactory.getLogger(FirstAdminBootstrap.class);

    private final BootstrapAdminProperties properties;
    private final AppUserRepository users;
    private final RoleRepository roles;
    private final UserRoleScopeRepository grants;
    private final PasswordPolicy policy;
    private final PasswordEncoder encoder;
    private final TransactionOperations transactions;
    private final AuditLog audit;

    FirstAdminBootstrap(BootstrapAdminProperties properties, AppUserRepository users, RoleRepository roles,
                        UserRoleScopeRepository grants, PasswordPolicy policy, PasswordEncoder encoder,
                        TransactionOperations transactions, AuditLog audit) {
        this.properties = properties;
        this.users = users;
        this.roles = roles;
        this.grants = grants;
        this.policy = policy;
        this.encoder = encoder;
        this.transactions = transactions;
        this.audit = audit;
    }

    @Override
    public void run(ApplicationArguments args) {
        bootstrap();
    }

    Outcome bootstrap() {
        if (properties.partiallyConfigured()) {
            throw new IllegalStateException(
                    "Set both PP_BOOTSTRAP_ADMIN_USERNAME and PP_BOOTSTRAP_ADMIN_PASSWORD, or neither.");
        }
        if (users.count() > 0) {
            if (properties.configured()) {
                log.warn("PP_BOOTSTRAP_ADMIN_* is set but users already exist: ignored. "
                        + "Remove these variables from the environment.");
            }
            return Outcome.USERS_EXIST;
        }
        if (!properties.configured()) {
            log.warn("No users exist. Set PP_BOOTSTRAP_ADMIN_USERNAME and PP_BOOTSTRAP_ADMIN_PASSWORD "
                    + "and restart to create the first administrator.");
            return Outcome.NOT_CONFIGURED;
        }

        String username;
        try {
            username = AppUser.normalizeUsername(properties.username());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("PP_BOOTSTRAP_ADMIN_USERNAME is not a valid username: " + invalid.getMessage());
        }
        List<String> violations = policy.violations(properties.password(), username, null);
        if (!violations.isEmpty()) {
            throw new IllegalStateException("PP_BOOTSTRAP_ADMIN_PASSWORD breaks the password rules: " + violations);
        }

        try {
            transactions.executeWithoutResult(status -> {
                AppUser admin = users.saveAndFlush(
                        new AppUser(username, properties.displayName(), encoder.encode(properties.password())));
                Role role = roles.findByCode(ADMIN_ROLE)
                        .orElseThrow(() -> new IllegalStateException("Role " + ADMIN_ROLE + " is missing (V004 seed)"));
                grants.saveAndFlush(new UserRoleScope(admin, role, AccessScope.global()));
                audit.record(AuditEvent.of(AuditAction.USER_CREATED).entity("AppUser", admin.getId())
                .after(Map.of("username", username)).reason("First-admin bootstrap"));
                audit.record(AuditEvent.of(AuditAction.ROLE_GRANTED).entity("AppUser", admin.getId())
                .after(Map.of("role", "SYSTEM_ADMIN", "scope", "GLOBAL")).reason("First-admin bootstrap"));
            });
        } catch (DataIntegrityViolationException createdConcurrently) {
            log.info("First administrator was created by another instance starting at the same time.");
            return Outcome.CREATED_ELSEWHERE;
        }

        log.info("Created first administrator '{}'. They must change the password at first login.", username);
        return Outcome.CREATED;
    }
}