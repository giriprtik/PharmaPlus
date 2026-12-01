package np.pharmaplus.identity.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Session rules that our code enforces itself. The idle timeout is enforced by Spring Session
 * (server.servlet.session.timeout), so it isn't here.
 *
 * Read from application.yml for now; moves to the admin-editable settings module in Step 5 (F20).
 */
@ConfigurationProperties("pharmaplus.security")
record SessionPolicyProperties(Duration sessionMaxAge) {

    SessionPolicyProperties {
        if (sessionMaxAge == null) {
            sessionMaxAge = Duration.ofHours(24);
        }
        if (sessionMaxAge.isNegative()) {
            throw new IllegalArgumentException("pharmaplus.security.session-max-age must be >= 0 (0 = unlimited)");
        }
    }
}