package np.pharmaplus.platform.internal;

import np.pharmaplus.shared.settings.SettingKey;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Lets integration tests in other modules change a setting and restore defaults, with the cache cleared
 * (a stale cached value would leak into other test classes sharing the same app context).
 * Lives in test sources, so it never ships.
 */
@Component
public class SettingsTestSupport {

    private final SettingsService settings;
    private final JdbcTemplate jdbc;

    SettingsTestSupport(SettingsService settings, JdbcTemplate jdbc) {
        this.settings = settings;
        this.jdbc = jdbc;
    }

    public void set(SettingKey key, String value) {
        Integer version = settings.all().stream()
                .filter(v -> v.key().equals(key.key())).findFirst().orElseThrow().version();
        settings.update(key.key(), value, version);
    }

    public void resetAll() {
        jdbc.update("DELETE FROM dbo.app_setting");
        settings.evictCache();
    }
}