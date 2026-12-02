package np.pharmaplus.identity.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Lockout rules. From application.yml for now; moves to the admin settings module in Step 5 (F20). */
@ConfigurationProperties("pharmaplus.security.login")
record LoginPolicyProperties(Integer maxFailedAttempts, Duration lockoutDuration) {

    LoginPolicyProperties {
        if (maxFailedAttempts == null) {
            maxFailedAttempts = 5;
        }
        if (lockoutDuration == null) {
            lockoutDuration = Duration.ofMinutes(15);
        }
        if (maxFailedAttempts < 1) {
            throw new IllegalArgumentException("pharmaplus.security.login.max-failed-attempts must be >= 1");
        }
        if (lockoutDuration.isNegative() || lockoutDuration.isZero()) {
            throw new IllegalArgumentException("pharmaplus.security.login.lockout-duration must be > 0");
        }
    }
}