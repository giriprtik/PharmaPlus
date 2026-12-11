package np.pharmaplus.shared.settings;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;

/**
 * Every admin-adjustable setting: type, default and allowed range.
 * Ranges are security floors too: the admin UI can never go below them.
 * Adding a setting = adding a constant here (no migration needed; only changed values are stored).
 */
public enum SettingKey {

    SESSION_IDLE_TIMEOUT_MINUTES("security.session.idle-timeout-minutes", ValueType.INTEGER, "10", "5", "120", true),
    LOCKOUT_MAX_ATTEMPTS("security.lockout.max-attempts", ValueType.INTEGER, "5", "3", "10", false),
    LOCKOUT_DURATION_MINUTES("security.lockout.duration-minutes", ValueType.INTEGER, "15", "5", "1440", false),
    PASSWORD_MIN_LENGTH("security.password.min-length", ValueType.INTEGER, "10", "10", "64", true),
    DISCOUNT_MAX_WITHOUT_OVERRIDE_PERCENT("sales.discount.max-without-override-percent", ValueType.DECIMAL, "5", "0", "100", true),
    POS_OFFLINE_MAX_PENDING_SALES("pos.offline.max-pending-sales", ValueType.INTEGER, "500", "0", "5000", true),
    POS_OFFLINE_MAX_HOURS("pos.offline.max-hours", ValueType.INTEGER, "24", "0", "72", true),
    INVENTORY_NEAR_EXPIRY_MONTHS("inventory.near-expiry-months", ValueType.INTEGER, "3", "1", "12", true),
    CALENDAR_REVIEW_DAYS_BEFORE("platform.calendar.review-days-before", ValueType.INTEGER, "30", "7", "90", false),
    TAX_VAT_RATE_PERCENT("tax.vat.rate-percent", ValueType.INTEGER, "13", "0", "30", true),
    SALES_RETURN_WINDOW_DAYS("sales.return.window-days", ValueType.INTEGER, "7", "0", "365", true);

    public enum ValueType { INTEGER, DECIMAL }

    /** Decimal settings (percentages) allow at most this many decimal places. */
    public static final int MAX_DECIMAL_SCALE = 2;
    public static final int MAX_RAW_LENGTH = 50;

    private final String key;
    private final ValueType type;
    private final BigDecimal defaultValue;
    private final BigDecimal min;
    private final BigDecimal max;
    private final boolean clientVisible;

    SettingKey(String key, ValueType type, String defaultValue, String min, String max, boolean clientVisible) {
        this.key = key;
        this.type = type;
        this.defaultValue = new BigDecimal(defaultValue);
        this.min = new BigDecimal(min);
        this.max = new BigDecimal(max);
        this.clientVisible = clientVisible;
    }

    public String key() { return key; }
    public ValueType type() { return type; }
    public BigDecimal min() { return min; }
    public BigDecimal max() { return max; }
    /** Safe to send to any signed-in user (UI timeouts, POS limits). Lockout settings are not. */
    public boolean clientVisible() { return clientVisible; }
    public String defaultValue() { return canonical(defaultValue); }

    public static Optional<SettingKey> fromKey(String key) {
        return Arrays.stream(values()).filter(k -> k.key.equals(key)).findFirst();
    }

    /**
     * Validates admin input and returns the canonical stored form ("007" → "7", "5.50" → "5.5").
     * @throws InvalidSettingValueException with a reason the API turns into an error code
     */
    public String normalize(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > MAX_RAW_LENGTH) {
            throw new InvalidSettingValueException(this, InvalidSettingValueException.Reason.NOT_A_NUMBER);
        }
        BigDecimal value;
        try {
            value = new BigDecimal(raw.strip());
        } catch (NumberFormatException e) {
            throw new InvalidSettingValueException(this, InvalidSettingValueException.Reason.NOT_A_NUMBER);
        }
        BigDecimal stripped = value.stripTrailingZeros();
        int allowedScale = type == ValueType.INTEGER ? 0 : MAX_DECIMAL_SCALE;
        if (stripped.scale() > allowedScale) {
            throw new InvalidSettingValueException(this, InvalidSettingValueException.Reason.TOO_PRECISE);
        }
        if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            throw new InvalidSettingValueException(this, InvalidSettingValueException.Reason.OUT_OF_RANGE);
        }
        return canonical(value);
    }

    /** Parses a stored value; falls back to the default if a stored row is somehow invalid (never crash on config). */
    public BigDecimal parseStored(String stored) {
        try {
            return new BigDecimal(normalize(stored));
        } catch (InvalidSettingValueException e) {
            return defaultValue;
        }
    }

    private static String canonical(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return (stripped.scale() < 0 ? stripped.setScale(0) : stripped).toPlainString();
    }
}