package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.IdentityErrors;
import np.pharmaplus.identity.api.IdentityLimits;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.shared.settings.Settings;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The rules for a NEW password. Length over complexity (NIST SP 800-63B): no "must contain a symbol",
 * no forced expiry. Minimum is counted in characters (admin setting); maximum in UTF-8 bytes (bcrypt reads only 72).
 */
@Component
class PasswordPolicy {

    static final String BLANK = "BLANK";
    static final String TOO_SHORT = "TOO_SHORT";
    static final String TOO_LONG = "TOO_LONG";
    static final String CONTAINS_USERNAME = "CONTAINS_USERNAME";
    static final String SAME_AS_CURRENT = "SAME_AS_CURRENT";

    /** Usernames shorter than this only block an exact match ("ram" must not block "Programming-2026"). */
    private static final int CONTAINS_CHECK_MIN_USERNAME = 4;

    private final Settings settings;
    private final PasswordEncoder encoder;

    PasswordPolicy(Settings settings, PasswordEncoder encoder) {
        this.settings = settings;
        this.encoder = encoder;
    }

    /** Current minimum (admin setting, never below the floor in SettingKey). Applies to NEW passwords only. */
    int minLength() {
        return settings.intValue(SettingKey.PASSWORD_MIN_LENGTH);
    }

    /** True if bcrypt can't handle it. Also used at login, before bcrypt ever sees the password. */
    static boolean exceedsBcryptLimit(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length > IdentityLimits.PASSWORD_MAX_BYTES;
    }

    /** @param currentHash the user's current hash, or null for a brand-new user */
    List<String> violations(String password, String username, String currentHash) {
        return violations(password, username, currentHash, minLength());
    }

    void check(String password, String username, String currentHash) {
        int minLength = minLength();   // read once: the rule and the error details always agree
        List<String> violations = violations(password, username, currentHash, minLength);
        if (!violations.isEmpty()) {
            throw new BusinessException(IdentityErrors.PASSWORD_POLICY_VIOLATION,
                    "The new password does not meet the password rules.",
                    Map.of("violations", violations,
                           "minLength", minLength,
                           "maxBytes", IdentityLimits.PASSWORD_MAX_BYTES));
        }
    }

    private List<String> violations(String password, String username, String currentHash, int minLength) {
        List<String> violations = new ArrayList<>();
        if (password == null || password.isBlank()) {
            violations.add(BLANK);
            return violations;
        }
        if (password.codePointCount(0, password.length()) < minLength) {
            violations.add(TOO_SHORT);
        }
        boolean tooLong = exceedsBcryptLimit(password);
        if (tooLong) {
            violations.add(TOO_LONG);
        }
        if (username != null && containsUsername(password, username)) {
            violations.add(CONTAINS_USERNAME);
        }
        if (currentHash != null && !tooLong && encoder.matches(password, currentHash)) {
            violations.add(SAME_AS_CURRENT);
        }
        return violations;
    }

    private static boolean containsUsername(String password, String username) {
        String p = password.toLowerCase(Locale.ROOT);
        String u = username.toLowerCase(Locale.ROOT);
        return u.length() >= CONTAINS_CHECK_MIN_USERNAME ? p.contains(u) : p.equals(u);
    }
}