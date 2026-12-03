package np.pharmaplus.shared.settings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.util.Arrays;

import static np.pharmaplus.shared.settings.SettingKey.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SettingKeyTest {

    @ParameterizedTest
    @EnumSource(SettingKey.class)
    void defaultIsValidAndWithinRange(SettingKey key) {
        assertThat(key.normalize(key.defaultValue())).isEqualTo(key.defaultValue());
        assertThat(key.min()).isLessThanOrEqualTo(key.max());
    }

    @ParameterizedTest
    @EnumSource(SettingKey.class)
    void keyFitsTheDatabaseCheck(SettingKey key) {
        assertThat(key.key()).matches("[a-z0-9.-]+").hasSizeLessThanOrEqualTo(100);
    }

    @Test
    void keysAreUnique() {
        assertThat(Arrays.stream(values()).map(SettingKey::key)).doesNotHaveDuplicates();
    }

    @Test
    void securityFloorsCannotBeLowered() {
        assertRejected(PASSWORD_MIN_LENGTH, "9", InvalidSettingValueException.Reason.OUT_OF_RANGE);
        assertRejected(LOCKOUT_MAX_ATTEMPTS, "0", InvalidSettingValueException.Reason.OUT_OF_RANGE);
        assertRejected(SESSION_IDLE_TIMEOUT_MINUTES, "121", InvalidSettingValueException.Reason.OUT_OF_RANGE);
    }

    @Test
    void normalizesToCanonicalForm() {
        assertThat(PASSWORD_MIN_LENGTH.normalize(" 012 ")).isEqualTo("12");
        assertThat(DISCOUNT_MAX_WITHOUT_OVERRIDE_PERCENT.normalize("7.50")).isEqualTo("7.5");
        assertThat(DISCOUNT_MAX_WITHOUT_OVERRIDE_PERCENT.normalize("10.00")).isEqualTo("10");
        assertThat(POS_OFFLINE_MAX_PENDING_SALES.normalize("0")).isEqualTo("0");
    }

    @Test
    void rejectsBadInput() {
        assertRejected(PASSWORD_MIN_LENGTH, "abc", InvalidSettingValueException.Reason.NOT_A_NUMBER);
        assertRejected(PASSWORD_MIN_LENGTH, "", InvalidSettingValueException.Reason.NOT_A_NUMBER);
        assertRejected(PASSWORD_MIN_LENGTH, null, InvalidSettingValueException.Reason.NOT_A_NUMBER);
        assertRejected(PASSWORD_MIN_LENGTH, "1".repeat(51), InvalidSettingValueException.Reason.NOT_A_NUMBER);
        assertRejected(PASSWORD_MIN_LENGTH, "12.5", InvalidSettingValueException.Reason.TOO_PRECISE);
        assertRejected(DISCOUNT_MAX_WITHOUT_OVERRIDE_PERCENT, "5.125", InvalidSettingValueException.Reason.TOO_PRECISE);
        assertRejected(DISCOUNT_MAX_WITHOUT_OVERRIDE_PERCENT, "1e2", null);   // 100 is allowed; exponent form still parses
    }

    @Test
    void invalidStoredValueFallsBackToDefault() {
        assertThat(LOCKOUT_MAX_ATTEMPTS.parseStored("garbage")).isEqualByComparingTo("5");
        assertThat(LOCKOUT_MAX_ATTEMPTS.parseStored("7")).isEqualByComparingTo("7");
    }

    @Test
    void lockoutSettingsAreNotSentToClients() {
        assertThat(LOCKOUT_MAX_ATTEMPTS.clientVisible()).isFalse();
        assertThat(LOCKOUT_DURATION_MINUTES.clientVisible()).isFalse();
    }

    @Test
    void intValueRejectsDecimalSettings() {
        Settings settings = key -> BigDecimal.ONE;
        assertThat(settings.intValue(LOCKOUT_MAX_ATTEMPTS)).isEqualTo(1);
        assertThatThrownBy(() -> settings.intValue(DISCOUNT_MAX_WITHOUT_OVERRIDE_PERCENT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static void assertRejected(SettingKey key, String raw, InvalidSettingValueException.Reason reason) {
        if (reason == null) {
            assertThat(key.normalize(raw)).isEqualTo("100");
            return;
        }
        assertThatThrownBy(() -> key.normalize(raw))
                .isInstanceOfSatisfying(InvalidSettingValueException.class, e -> assertThat(e.reason()).isEqualTo(reason));
    }
}