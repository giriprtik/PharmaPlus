package np.pharmaplus.identity.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.shared.settings.Settings;

import org.springframework.transaction.annotation.Propagation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Records login outcomes for lockout. Each method commits in its OWN transaction, so a failed login's count is
 * saved even though the login request then ends with an exception. 
 * REQUIRES_NEW: always commits on its own, even when the caller's transaction rolls back.
 */
@Service
class LoginAttemptService {

    private final AppUserRepository users;
    private final Settings settings;
    private final Clock clock;
    private final AuditLog audit;

    LoginAttemptService(AppUserRepository users, Settings settings, Clock clock, AuditLog audit) {
        this.users = users;
        this.settings = settings;
        this.clock = clock;
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void recordFailure(String rawUsername) {
        String username;
        try {
            username = AppUser.normalizeUsername(rawUsername);
        } catch (IllegalArgumentException invalidFormat) {
            return;                                   // can't be a real user
        }
        Instant now = clock.instant();
        int maxAttempts = settings.intValue(SettingKey.LOCKOUT_MAX_ATTEMPTS);
        Duration lockout = Duration.ofMinutes(settings.intValue(SettingKey.LOCKOUT_DURATION_MINUTES));
        users.recordFailedLogin(username, now, maxAttempts, now.plus(lockout));

        // The typed username is NOT stored for unknown users: people sometimes type their password into that box.
        AuditEvent failed = AuditEvent.of(AuditAction.LOGIN_FAILED).actor(null, "anonymous");
        audit.record(users.findByUsername(username)
                .map(u -> failed.entity("AppUser", u.getId()))
                .orElse(failed.reason("Unknown username")));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void recordSuccess(Long userId, String username) {
        users.recordSuccessfulLogin(userId, username, clock.instant());
        audit.record(AuditEvent.of(AuditAction.LOGIN_SUCCEEDED).entity("AppUser", userId).actor(userId, username));
    }
}