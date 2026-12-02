package np.pharmaplus.identity.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.time.Clock;
import java.time.Instant;

/**
 * Records login outcomes for lockout. Each method commits in its OWN transaction, so a failed login's count is
 * saved even though the login request then ends with an exception. 
 * REQUIRES_NEW: always commits on its own, even when the caller's transaction rolls back.
 */
@Service
class LoginAttemptService {

    private final AppUserRepository users;
    private final LoginPolicyProperties policy;
    private final Clock clock;

    LoginAttemptService(AppUserRepository users, LoginPolicyProperties policy, Clock clock) {
        this.users = users;
        this.policy = policy;
        this.clock = clock;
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
        users.recordFailedLogin(username, now, policy.maxFailedAttempts(), now.plus(policy.lockoutDuration()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void recordSuccess(Long userId, String username) {
        users.recordSuccessfulLogin(userId, username, clock.instant());
    }
}