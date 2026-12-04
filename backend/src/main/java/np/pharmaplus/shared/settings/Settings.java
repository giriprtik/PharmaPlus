package np.pharmaplus.shared.settings;

import java.math.BigDecimal;

/** Read-only access to current settings for other modules. Implemented in platform.internal (File 2). */
public interface Settings {

    BigDecimal value(SettingKey key);

    default int intValue(SettingKey key) {
        if (key.type() != SettingKey.ValueType.INTEGER) {
            throw new IllegalArgumentException(key.key() + " is not an integer setting");
        }
        return value(key).intValueExact();
    }
}