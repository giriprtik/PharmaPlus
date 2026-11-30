package np.pharmaplus.shared.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * One set of rules for normalising text going into entities.
 *
 * Entities call these in their constructors and update methods, so an entity can
 * never hold an untrimmed name, a lower-case code, or a value longer than its column.
 * (Too-long values would otherwise reach SQL Server and fail with
 * "String or binary data would be truncated": a 500 instead of a clear message.)
 *
 * Violations throw IllegalArgumentException: by the time data reaches an entity,
 * the API layer (@Valid) should already have rejected it, so reaching here is a bug.
 */
public final class Text {

    /** Same rule as the ck_*_code constraints in the database. */
    private static final Pattern CODE = Pattern.compile("^[A-Z0-9_-]{2,20}$");

    /**
     * For DTO @Pattern: same rule, but accepts lower case and surrounding spaces,
     * because code() trims and upper-cases before storing (" ktm-01 " -> "KTM-01").
     */
    public static final String CODE_INPUT_REGEX = "\\s*[A-Za-z0-9_-]{2,20}\\s*";
    public static final String CODE_INPUT_MESSAGE = "must be 2-20 characters: letters, digits, _ or -";

    private Text() { }   // static helpers only

    /** Trims, upper-cases and validates a business code: " ktm-01 " -> "KTM-01". */
    public static String code(String raw, String field) {
        if (raw == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        // Locale.ROOT: never the server's locale. In Turkish, "i".toUpperCase() is "İ", not "I".
        String value = raw.strip().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(value).matches()) {
            throw new IllegalArgumentException(field + " must be 2-20 characters: A-Z, 0-9, _ or -");
        }
        return value;
    }

    /** Required free text: trimmed, not blank, at most maxLength characters. */
    public static String required(String raw, String field, int maxLength) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return checkLength(raw.strip(), field, maxLength);
    }

    /** Optional free text: blank becomes null, otherwise trimmed and length-checked. */
    public static String optional(String raw, String field, int maxLength) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return checkLength(raw.strip(), field, maxLength);
    }

    /** Exactly n digits, e.g. a 9-digit PAN. */
    public static String digits(String raw, String field, int exactLength) {
        String value = required(raw, field, exactLength);
        if (value.length() != exactLength || !value.chars().allMatch(c -> c >= '0' && c <= '9')) {
            throw new IllegalArgumentException(field + " must be exactly " + exactLength + " digits");
        }
        return value;
    }

    private static String checkLength(String value, String field, int maxLength) {
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(field + " must be at most " + maxLength + " characters");
        }
        return value;
    }
}