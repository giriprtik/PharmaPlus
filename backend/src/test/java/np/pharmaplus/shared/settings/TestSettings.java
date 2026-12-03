package np.pharmaplus.shared.settings;

import java.math.BigDecimal;
import java.util.Map;

/** Settings for unit tests: defaults, optionally with overrides. */
public final class TestSettings {

    private TestSettings() {}

    public static Settings defaults() {
        return key -> new BigDecimal(key.defaultValue());
    }

    public static Settings with(Map<SettingKey, String> overrides) {
        return key -> new BigDecimal(overrides.getOrDefault(key, key.defaultValue()));
    }
}