package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.IdentityLimits;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Password rules. From application.yml for now; admin settings in Step 5 (F20). */
@ConfigurationProperties("pharmaplus.security.password")
record PasswordPolicyProperties(Integer minLength) {

    PasswordPolicyProperties {
        if (minLength == null) {
            minLength = 10;
        }
        if (minLength < 8 || minLength > IdentityLimits.PASSWORD_MAX_BYTES) {
            throw new IllegalArgumentException("pharmaplus.security.password.min-length must be between 8 and 72");
        }
    }
}