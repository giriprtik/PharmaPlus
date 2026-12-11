package np.pharmaplus.sales.internal;

import np.pharmaplus.sales.internal.SaleMath.LineInput;
import np.pharmaplus.sales.internal.SaleMath.Method;
import np.pharmaplus.sales.internal.SaleMath.Tender;
import np.pharmaplus.sales.internal.SaleMath.Totals;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static np.pharmaplus.sales.internal.SaleMath.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SaleMathTest {

    private static BigDecimal d(String v) { return new BigDecimal(v); }

    private static LineInput line(String mrpPerBase, String pack, String qty, String disc, boolean vatable, String cost) {
        return new LineInput(mrpPerBase == null ? null : d(mrpPerBase), d(pack), d(qty), disc == null ? null : d(disc),
                vatable, d("13"), cost == null ? null : d(cost));
    }

    @Test
    void looseTabletsAndWholeStripsPriceFromTheSameMrp() {
        // MRP Rs 30 per strip of 10 → 3.0000 per tablet
        var loose = amounts(line("3.0000", "1", "4", null, false, "2.2727"));
        var strips = amounts(line("3.0000", "10", "2", null, false, "2.2727"));

        assertThat(loose.unitPrice()).isEqualByComparingTo("3.00");
        assertThat(loose.net()).isEqualByComparingTo("12.00");
        assertThat(loose.exempt()).isEqualByComparingTo("12.00");
        assertThat(strips.unitPrice()).isEqualByComparingTo("30.00");
        assertThat(strips.baseQty()).isEqualByComparingTo("20");
        assertThat(strips.cost()).isEqualByComparingTo("45.45");                 // 2.2727 × 20
    }

    @Test
    void vatIsBackedOutOfTheMrp() {
        var a = amounts(line("113.0000", "1", "1", null, true, null));           // Rs 113 incl. 13% VAT

        assertThat(a.net()).isEqualByComparingTo("113.00");
        assertThat(a.vat()).isEqualByComparingTo("13.00");
        assertThat(a.taxable()).isEqualByComparingTo("100.00");
        assertThat(a.exempt()).isEqualByComparingTo("0.00");
        assertThat(a.cost()).isNull();                                            // unknown cost stays unknown
    }

    @Test
    void discountRoundsToThePaisa_andBelowCostIsFlagged() {
        var a = amounts(line("2.7273", "1", "3", "10", false, "2.5000"));        // 3 × 2.73 = 8.19, 10% = 0.82

        assertThat(a.gross()).isEqualByComparingTo("8.19");
        assertThat(a.discount()).isEqualByComparingTo("0.82");
        assertThat(a.net()).isEqualByComparingTo("7.37");
        assertThat(a.belowCost()).isTrue();                                       // 7.37 < 3 × 2.50 = 7.50
        assertThat(amounts(line("2.7273", "1", "3", null, false, "2.5000")).belowCost()).isFalse();
    }

    @Test
    void badLinesAreReportedNotPriced() {
        assertThat(violations(line(null, "1", "1", null, false, null))).containsExactly(NO_MRP);
        assertThat(violations(line("1", "1", "0", null, false, null))).containsExactly(QTY_INVALID);
        assertThat(violations(line("1", "1", "1.0001", null, false, null))).containsExactly(QTY_INVALID);
        assertThat(violations(line("1", "1", "1", "101", false, null))).containsExactly(DISCOUNT_INVALID);
        assertThatThrownBy(() -> amounts(line(null, "1", "1", null, false, null))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void totalsAddRoundedLines_andUnknownCostMakesTheTotalCostUnknown() {
        var t = Totals.ZERO.plus(amounts(line("113.0000", "1", "1", null, true, "50")))
                           .plus(amounts(line("3.0000", "1", "4", null, false, null)));
        assertThat(t.total()).isEqualByComparingTo("125.00");
        assertThat(t.vat()).isEqualByComparingTo("13.00");
        assertThat(t.exempt()).isEqualByComparingTo("12.00");
        assertThat(t.cost()).isNull();
    }

    @Test
    void paymentsCoverTheTotal_changeOnlyFromCash() {
        BigDecimal total = d("125.00");
        assertThat(paymentViolations(List.of(new Tender(Method.CASH, d("200"))), total)).isEmpty();
        assertThat(payment(List.of(new Tender(Method.CASH, d("200"))), total).change()).isEqualByComparingTo("75.00");
        assertThat(paymentViolations(List.of(new Tender(Method.CARD, d("100"))), total)).containsExactly(UNDERPAID);
        assertThat(paymentViolations(List.of(new Tender(Method.QR, d("130"))), total)).containsExactly(CHANGE_WITHOUT_CASH);
        assertThat(paymentViolations(List.of(new Tender(Method.CARD, d("100")), new Tender(Method.CASH, d("50"))), total)).isEmpty();
        assertThat(paymentViolations(List.of(), total)).containsExactly(NO_PAYMENT);
        assertThat(paymentViolations(List.of(new Tender(Method.CASH, d("1.005"))), total)).containsExactly(PAYMENT_INVALID);
    }
}