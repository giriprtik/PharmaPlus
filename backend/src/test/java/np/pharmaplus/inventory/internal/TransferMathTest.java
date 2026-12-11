package np.pharmaplus.inventory.internal;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferMathTest {

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    @Test
    void aCleanArrivalMovesEverything() {
        var a = TransferMath.arrival(d("100"), d("100"));
        assertThat(a.clean()).isTrue();
        assertThat(a.moved()).isEqualByComparingTo("100");
    }

    @Test
    void lessArrivingMovesWhatCameAndLeavesTheRestInTransitAsShort() {
        var a = TransferMath.arrival(d("100"), d("92"));
        assertThat(a.moved()).isEqualByComparingTo("92");
        assertThat(a.discrepancy()).isEqualTo(TransferMath.Kind.SHORT);
        assertThat(a.discrepancyQty()).isEqualByComparingTo("8");
        assertThat(TransferMath.arrival(d("10"), d("0")).moved()).isEqualByComparingTo("0");   // nothing came
    }

    @Test
    void moreArrivingMovesOnlyWhatWasSent_andRecordsTheExcess() {
        var a = TransferMath.arrival(d("100"), d("103"));
        assertThat(a.moved()).isEqualByComparingTo("100");
        assertThat(a.discrepancy()).isEqualTo(TransferMath.Kind.EXCESS);
        assertThat(a.discrepancyQty()).isEqualByComparingTo("3");
        assertThatThrownBy(() -> TransferMath.arrival(d("10"), d("-1"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aRequisitionIsOpenThenPartThenFilled() {
        var asked = List.of(d("100"), d("50"));
        assertThat(TransferMath.requisitionStatus(asked, List.of(d("0"), d("0")))).isEqualTo(TransferMath.RequisitionStatus.OPEN);
        assertThat(TransferMath.requisitionStatus(asked, List.of(d("100"), d("0")))).isEqualTo(TransferMath.RequisitionStatus.PARTIAL);
        assertThat(TransferMath.requisitionStatus(asked, List.of(d("100"), d("60")))).isEqualTo(TransferMath.RequisitionStatus.FILLED);
        assertThat(TransferMath.outstanding(d("50"), d("60"))).isEqualByComparingTo("0");
        assertThat(TransferMath.outstanding(d("50"), d("20"))).isEqualByComparingTo("30");
    }
}