package np.pharmaplus.platform.internal;

import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.platform.api.PlatformErrors;
import np.pharmaplus.shared.error.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import static np.pharmaplus.shared.settings.SettingKey.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SettingsServiceIntegrationTest extends AbstractIntegrationTest {
    @Autowired SettingsService settings;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void backToDefaults() {   // settings are global: never leak a change into other tests
        jdbc.update("DELETE FROM dbo.app_setting");
        settings.evictCache();
    }

    @Test
    void defaultsApplyWhenNothingIsStored() {
        assertThat(settings.intValue(LOCKOUT_MAX_ATTEMPTS)).isEqualTo(5);
        assertThat(settings.all()).allSatisfy(v -> {
            assertThat(v.changed()).isFalse();
            assertThat(v.version()).isNull();
        });
    }

    @Test
    void updateStoresTheCanonicalValueAndIsReadBack() {
        var view = settings.update(DISCOUNT_MAX_WITHOUT_OVERRIDE_PERCENT.key(), "7.50", null);

        assertThat(view.value()).isEqualTo("7.5");
        assertThat(view.changed()).isTrue();
        assertThat(view.version()).isNotNull();
        assertThat(view.updatedBy()).isNotBlank();
        assertThat(settings.value(DISCOUNT_MAX_WITHOUT_OVERRIDE_PERCENT)).isEqualByComparingTo("7.5");
    }

    @Test
    void invalidValueIsRejectedWithReasonAndRange() {
        assertThatThrownBy(() -> settings.update(PASSWORD_MIN_LENGTH.key(), "8", null))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(PlatformErrors.INVALID_SETTING_VALUE);
                    assertThat(e.details()).containsEntry("reason", "OUT_OF_RANGE").containsEntry("min", "10");
                });
    }

    @Test
    void staleOrMissingVersionIsAConflict() {
        var first = settings.update(LOCKOUT_MAX_ATTEMPTS.key(), "6", null);

        assertThatThrownBy(() -> settings.update(LOCKOUT_MAX_ATTEMPTS.key(), "7", null))      // thinks it's still default
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThatThrownBy(() -> settings.update(LOCKOUT_MAX_ATTEMPTS.key(), "7", first.version() + 1))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(settings.update(LOCKOUT_MAX_ATTEMPTS.key(), "7", first.version()).value()).isEqualTo("7");
    }

    @Test
    void resetReturnsToTheDefault() {
        var changed = settings.update(POS_OFFLINE_MAX_HOURS.key(), "12", null);

        var reset = settings.reset(POS_OFFLINE_MAX_HOURS.key(), changed.version());

        assertThat(reset.changed()).isFalse();
        assertThat(settings.intValue(POS_OFFLINE_MAX_HOURS)).isEqualTo(24);
        assertThat(settings.reset(POS_OFFLINE_MAX_HOURS.key(), null).changed()).isFalse();   // already default: no-op
    }

    @Test
    void unknownKeyIsNotFound() {
        assertThatThrownBy(() -> settings.update("no.such.setting", "1", null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(PlatformErrors.UNKNOWN_SETTING));
    }

    @Test
    void clientValuesNeverIncludeLockoutSettings() {
        assertThat(settings.clientValues())
                .containsKeys(SESSION_IDLE_TIMEOUT_MINUTES.key(), DISCOUNT_MAX_WITHOUT_OVERRIDE_PERCENT.key())
                .doesNotContainKeys(LOCKOUT_MAX_ATTEMPTS.key(), LOCKOUT_DURATION_MINUTES.key());
    }

    @Test
    void aCorruptStoredValueFallsBackToTheDefault() {
        jdbc.update("""
                INSERT INTO dbo.app_setting (setting_key, setting_value, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, 'abc', 0, SYSUTCDATETIME(), 'dba', SYSUTCDATETIME(), 'dba')""", LOCKOUT_MAX_ATTEMPTS.key());
        settings.evictCache();

        assertThat(settings.intValue(LOCKOUT_MAX_ATTEMPTS)).isEqualTo(5);
    }

    @Test
    void everyRegisteredKeyIsAcceptedByTheDatabase() {
        for (var key : np.pharmaplus.shared.settings.SettingKey.values()) {
            settings.update(key.key(), key.defaultValue(), null);
        }
        assertThat(settings.all()).allSatisfy(v -> assertThat(v.changed()).isTrue());
    }
}