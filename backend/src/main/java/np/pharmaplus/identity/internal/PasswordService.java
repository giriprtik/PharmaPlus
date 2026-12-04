package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.IdentityErrors;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.error.CommonErrors;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/** Changing your own password. Session handling (end others, refresh this one) is the controller's job. */
@Service
class PasswordService {

    private final AppUserRepository users;
    private final PasswordPolicy policy;
    private final PasswordEncoder encoder;
    private final LoginAttemptService loginAttempts;
    private final Clock clock;
    private final AuditLog audit;

    PasswordService(AppUserRepository users, PasswordPolicy policy, PasswordEncoder encoder,
                    LoginAttemptService loginAttempts, Clock clock, AuditLog audit) {
        this.users = users;
        this.policy = policy;
        this.encoder = encoder;
        this.loginAttempts = loginAttempts;
        this.clock = clock;
        this.audit = audit;
    }

    @Transactional
    void changePassword(Long userId, String currentPassword, String newPassword) {
        AppUser user = users.findById(userId)
                .orElseThrow(() -> new BusinessException(CommonErrors.NOT_FOUND, "User not found."));

        if (PasswordPolicy.exceedsBcryptLimit(currentPassword) || !encoder.matches(currentPassword, user.getPasswordHash())) {
            // Someone holding a stolen session must not be able to guess the password freely.
            loginAttempts.recordFailure(user.getUsername());          // REQUIRES_NEW: survives the rollback below
            throw new BusinessException(IdentityErrors.CURRENT_PASSWORD_INCORRECT, "The current password is incorrect.");
        }

        policy.check(newPassword, user.getUsername(), user.getPasswordHash());

        user.changePassword(encoder.encode(newPassword), clock.instant());
        users.saveAndFlush(user);

        audit.record(AuditEvent.of(AuditAction.PASSWORD_CHANGED).entity("AppUser", user.getId()));
    }
}