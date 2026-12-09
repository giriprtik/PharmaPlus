package np.pharmaplus.procurement.internal;

import np.pharmaplus.procurement.internal.PurchaseLineMath.LineInput;
import np.pharmaplus.procurement.internal.PurchaseLineMath.Totals;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static np.pharmaplus.procurement.internal.PurchaseLineMath.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PurchaseLineMathTest {

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    private static LineInput line(String qty, String free, String pack, String rate, String disc, boolean vatable) {
        return new LineInput(d(qty), free == null ? null : d(free), d(pack), d(rate), disc == null ? null : d(disc),
                vatable, d("13"));
    }

    @Test
    void exemptMedicineWithASchemeLowersTheUnitCost() {
        // 10 boxes of 100 tablets at Rs 250 a box, 1 box free ("10+1")
        var a = amounts(line("10", "1", "100", "250", null, false));

        assertThat(a.gross()).isEqualByComparingTo("2500.00");
        assertThat(a.vat()).isEqualByComparingTo("0.00");
        assertThat(a.total()).isEqualByComparingTo("2500.00");
        assertThat(a.receivedBaseQty().value()).isEqualByComparingTo("1100");
        assertThat(a.unitCost()).isEqualByComparingTo("2.2727");                 // 2500 / 1100, half-up at 4 dp
    }

    @Test
    void taxableLineWithDiscount_eachStepRoundsToThePaisa() {
        // 3 packs at Rs 99.99, 10% discount, 13% VAT
        var a = amounts(line("3", null, "1", "99.99", "10", true));

        assertThat(a.gross()).isEqualByComparingTo("299.97");
        assertThat(a.discount()).isEqualByComparingTo("30.00");                 // 29.997 → 30.00
        assertThat(a.net()).isEqualByComparingTo("269.97");
        assertThat(a.vat()).isEqualByComparingTo("35.10");                      // 35.0961 → 35.10
        assertThat(a.total()).isEqualByComparingTo("305.07");
        assertThat(a.unitCost()).isEqualByComparingTo("89.9900");               // VAT is not part of cost
        assertThat(a.gross().scale()).isEqualTo(2);
    }

    @Test
    void freeGoodsOnlyLineCostsNothingAndHasNoVat() {
        var a = amounts(line("0", "5", "10", "40", null, true));

        assertThat(a.total()).isEqualByComparingTo("0.00");
        assertThat(a.receivedBaseQty().value()).isEqualByComparingTo("50");
        assertThat(a.unitCost()).isEqualByComparingTo("0.0000");
    }

    @Test
    void halfAPaisaRoundsUp() {
        assertThat(amounts(line("1", null, "1", "0.005", null, false)).gross()).isEqualByComparingTo("0.01");
        assertThat(amounts(line("1", null, "1", "0.0049", null, false)).gross()).isEqualByComparingTo("0.00");
    }

    @Test
    void badInputIsReportedNotCalculated() {
        assertThat(violations(line("-1", null, "1", "10", null, false))).contains(QTY_INVALID);
        assertThat(violations(line("0", "0", "1", "10", null, false))).containsExactly(NOTHING_RECEIVED);
        assertThat(violations(line("1", null, "0", "10", null, false))).containsExactly(PACK_SIZE_INVALID);
        assertThat(violations(line("1", null, "1", "10.12345", null, false))).containsExactly(RATE_INVALID);
        assertThat(violations(line("1", null, "1", "10", "100.01", false))).containsExactly(DISCOUNT_INVALID);
        assertThat(violations(new LineInput(d("1"), null, d("1"), d("1"), null, true, null))).containsExactly(VAT_RATE_INVALID);
        assertThatThrownBy(() -> amounts(line("0", "0", "1", "1", null, false))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void totalsAreSumsOfRoundedLines() {
        var t = Totals.ZERO.plus(amounts(line("1", null, "1", "10.005", null, true)))     // 10.01 + 1.30
                           .plus(amounts(line("1", null, "1", "10.005", null, true)));
        assertThat(t.net()).isEqualByComparingTo("20.02");
        assertThat(t.vat()).isEqualByComparingTo("2.60");
        assertThat(t.total()).isEqualByComparingTo("22.62");
    }
}