package np.pharmaplus.sales.internal;

import np.pharmaplus.sales.internal.ReturnMath.Amounts;
import np.pharmaplus.sales.internal.ReturnMath.Refund;
import np.pharmaplus.sales.internal.SaleMath.Method;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReturnMathTest {

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    // 3 tablets sold for 10.00 gross, 9.00 net (10% off), VAT 1.04 (13% inside)
    private static final Amounts SOLD = new Amounts(d("3"), d("10.00"), d("9.00"), d("1.04"));

    @Test
    void thirdsAddUpExactlyToTheInvoiceLine() {
        var first = ReturnMath.share(SOLD, Amounts.ZERO, d("1"), true);
        assertThat(first.net()).isEqualByComparingTo("3.00");
        assertThat(first.vat()).isEqualByComparingTo("0.35");
        assertThat(first.taxable()).isEqualByComparingTo("2.65");
        assertThat(first.discount()).isEqualByComparingTo("0.33");     // 3.33 gross − 3.00 net

        var before = new Amounts(d("1"), first.gross(), first.net(), first.vat());
        var second = ReturnMath.share(SOLD, before, d("1"), true);
        before = before.plus(new Amounts(d("1"), second.gross(), second.net(), second.vat()));
        var last = ReturnMath.share(SOLD, before, d("1"), true);

        assertThat(first.gross().add(second.gross()).add(last.gross())).isEqualByComparingTo("10.00");
        assertThat(first.vat().add(second.vat()).add(last.vat())).isEqualByComparingTo("1.04");   // the last takes the remainder
        assertThat(last.vat()).isEqualByComparingTo("0.34");
    }

    @Test
    void exemptLinesHaveNoTaxable_andNoOneReturnsMoreThanWasSold() {
        var exempt = new Amounts(d("2"), d("6.00"), d("6.00"), d("0.00"));
        assertThat(ReturnMath.share(exempt, Amounts.ZERO, d("2"), false).taxable()).isEqualByComparingTo("0");
        assertThatThrownBy(() -> ReturnMath.share(SOLD, Amounts.ZERO, d("4"), true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ReturnMath.share(SOLD, Amounts.ZERO, d("0"), true)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theWindowIncludesItsLastDay() {
        LocalDate sold = LocalDate.of(2026, 12, 1);
        assertThat(ReturnMath.withinWindow(sold, LocalDate.of(2026, 12, 8), 7)).isTrue();
        assertThat(ReturnMath.withinWindow(sold, LocalDate.of(2026, 12, 9), 7)).isFalse();
    }

    @Test
    void refundsMustMatchTheTotal_andCardOrQrCannotTakeBackMoreThanTheyPaid() {
        Map<Method, BigDecimal> refundable = Map.of(Method.CARD, d("5.00"), Method.CASH, d("2.00"));
        assertThat(ReturnMath.refundViolations(List.of(new Refund(Method.CARD, d("5.00")), new Refund(Method.CASH, d("4.00"))),
                d("9.00"), refundable)).isEmpty();                       // cash is always allowed (R6)
        assertThat(ReturnMath.refundViolations(List.of(new Refund(Method.CARD, d("9.00"))), d("9.00"), refundable))
                .containsExactly("REFUND_EXCEEDS_TENDER");
        assertThat(ReturnMath.refundViolations(List.of(new Refund(Method.CASH, d("8.00"))), d("9.00"), refundable))
                .containsExactly("REFUND_MISMATCH");
        assertThat(ReturnMath.refundViolations(List.of(), d("9.00"), refundable)).containsExactly("NO_REFUND");
        assertThat(ReturnMath.refundViolations(List.of(new Refund(Method.CASH, d("-1"))), d("9.00"), refundable))
                .containsExactly("REFUND_INVALID");
    }

    @Test
    void theProposalGivesCardAndQrBackFirst_thenCash() {
        assertThat(ReturnMath.proposal(d("9.00"), Map.of(Method.CARD, d("5.00"), Method.QR, d("1.50"))))
                .containsExactly(new Refund(Method.CARD, d("5.00")), new Refund(Method.QR, d("1.50")),
                        new Refund(Method.CASH, d("2.50")));
    }
}