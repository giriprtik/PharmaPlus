package np.pharmaplus.inventory.internal;

import np.pharmaplus.inventory.api.ExpiryState;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExpiryAndAutoNumberTest {

    private static final LocalDate EXP = LocalDate.of(2027, 6, 30);

    @Test
    void expiredFromTheDayAfter_nearExpiryWithinTheSetting() {
        assertThat(Expiry.state(EXP, EXP, 3)).isEqualTo(ExpiryState.NEAR_EXPIRY);          // last usable day
        assertThat(Expiry.state(EXP, EXP.plusDays(1), 3)).isEqualTo(ExpiryState.EXPIRED);
        assertThat(Expiry.state(EXP, EXP.minusMonths(3), 3)).isEqualTo(ExpiryState.NEAR_EXPIRY);
        assertThat(Expiry.state(EXP, EXP.minusMonths(3).minusDays(1), 3)).isEqualTo(ExpiryState.OK);
        assertThat(Expiry.state(null, EXP, 3)).isEqualTo(ExpiryState.NONE);
        assertThat(Expiry.endOfMonth(2028, 2)).isEqualTo(LocalDate.of(2028, 2, 29));          // leap year
    }

    @Test
    void autoBatchNumbersCountUpPerDay() {
        LocalDate day = LocalDate.of(2026, 12, 9);
        assertThat(AutoBatchNumber.of(day, 1)).isEqualTo("AUTO-20261209-1");
        assertThat(AutoBatchNumber.next(null, day)).isEqualTo(1);
        assertThat(AutoBatchNumber.next("AUTO-20261209-7", day)).isEqualTo(8);
        assertThat(AutoBatchNumber.next("AUTO-20261208-7", day)).isEqualTo(1);                // another day
        assertThat(BatchRules.normalizeBatchNo(AutoBatchNumber.of(day, 12))).matches("[A-Z0-9/.\\-]{1,30}");
        assertThatThrownBy(() -> AutoBatchNumber.of(day, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}