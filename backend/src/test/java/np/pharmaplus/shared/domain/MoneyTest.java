package np.pharmaplus.shared.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Plain unit tests: no Spring, no database, run in milliseconds.
 * JUnit 5 + AssertJ  (~ xUnit + FluentAssertions).
 */
class MoneyTest {

    @Test
    void equalAmountsWithDifferentScaleAreEqual() {
        // The trap Money protects us from:
        assertThat(new BigDecimal("10.5")).isNotEqualTo(new BigDecimal("10.50"));
        // ...and the behaviour we want:
        assertThat(Money.of("10.5")).isEqualTo(Money.of("10.50"));
    }

    @Test
    void roundsHalfUpToTwoDecimals() {
        assertThat(Money.of("2.345").amount()).isEqualByComparingTo("2.35");
        assertThat(Money.of("2.344").amount()).isEqualByComparingTo("2.34");
        assertThat(Money.of("2.345").amount().scale()).isEqualTo(2);
    }

    @Test
    void rateTimesFactor() {
        Money lineTotal = Money.of("12.50").times(new BigDecimal("3"));
        assertThat(lineTotal).isEqualTo(Money.of("37.50"));
    }

    @Test
    void percentage() {
        assertThat(Money.of(1000).percent(new BigDecimal("13"))).isEqualTo(Money.of("130.00"));
        // 99.99 x 13% = 12.9987 -> rounds to 13.00
        assertThat(Money.of("99.99").percent(new BigDecimal("13"))).isEqualTo(Money.of("13.00"));
    }

    @Test
    void whyPercentUsesMovePointLeftNotDivide() {
        BigDecimal one = BigDecimal.ONE;
        // divide() without a scale throws when the result never ends (1 / 3 = 0.333...)
        assertThatThrownBy(() -> one.divide(new BigDecimal("3")))
                .isInstanceOf(ArithmeticException.class)
                .hasMessageContaining("Non-terminating decimal expansion");
        // movePointLeft(2) just shifts the decimal point: exact, can never throw
        assertThat(new BigDecimal("1299.87").movePointLeft(2)).isEqualByComparingTo("12.9987");
    }

    @Test
    void sumAndArithmetic() {
        Money total = Money.sum(List.of(Money.of("10.10"), Money.of("20.20"), Money.of("0.05")));
        assertThat(total).isEqualTo(Money.of("30.35"));
        assertThat(total.minus(Money.of("40")).isNegative()).isTrue();
        assertThat(Money.ZERO.isZero()).isTrue();
    }

    @Test
    void readableToString() {
        assertThat(Money.of("1500").toString()).isEqualTo("NPR 1500.00");
    }
}