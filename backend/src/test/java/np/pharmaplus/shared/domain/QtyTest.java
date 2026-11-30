package np.pharmaplus.shared.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QtyTest {

    @Test
    void negativeQuantityIsRejected() {
        assertThatThrownBy(() -> Qty.of("-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot be negative");
    }

    @Test
    void moreThanThreeDecimalsIsRejectedNotRounded() {
        assertThatThrownBy(() -> Qty.of("1.2345"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("more than 3 decimal places");
        assertThat(Qty.of("2.5").value()).isEqualByComparingTo("2.500");
    }

    @Test
    void cannotTakeOutMoreThanYouHave() {
        Qty onHand = Qty.of(10);
        assertThat(onHand.minus(Qty.of(4))).isEqualTo(Qty.of(6));
        assertThatThrownBy(() -> onHand.minus(Qty.of(11)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot be negative");
    }

    @Test
    void packConversion() {
        // 2 strips x 10 tablets per strip = 20 tablets
        assertThat(Qty.of(2).times(BigDecimal.TEN)).isEqualTo(Qty.of(20));
    }

    @Test
    void lineTotalFromRateAndQty() {
        // Money and Qty working together: 3 strips at Rs 12.50
        assertThat(Money.of("12.50").times(Qty.of(3))).isEqualTo(Money.of("37.50"));
    }

    @Test
    void comparisonsAndMin() {
        assertThat(Qty.of(5).isGreaterThan(Qty.of(3))).isTrue();
        assertThat(Qty.of(5).min(Qty.of(3))).isEqualTo(Qty.of(3));
        assertThat(Qty.of("10.000").toString()).isEqualTo("10");
    }
}