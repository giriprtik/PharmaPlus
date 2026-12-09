package np.pharmaplus.procurement.internal;

import np.pharmaplus.shared.domain.Qty;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * ADR-022 P2–P4: one purchase line in packs → amounts in NPR and quantity/cost in base units. No I/O, no Spring.
 * Amounts round half-up to the paisa per line; unit cost keeps 4 decimals (DECIMAL(19,4)).
 */
final class PurchaseLineMath {

    static final String QTY_INVALID = "QTY_INVALID";
    static final String FREE_QTY_INVALID = "FREE_QTY_INVALID";
    static final String NOTHING_RECEIVED = "NOTHING_RECEIVED";
    static final String RATE_INVALID = "RATE_INVALID";
    static final String DISCOUNT_INVALID = "DISCOUNT_INVALID";
    static final String PACK_SIZE_INVALID = "PACK_SIZE_INVALID";
    static final String VAT_RATE_INVALID = "VAT_RATE_INVALID";

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /**
     * @param qty             paid packs (may be 0 on a free-goods-only line)
     * @param freeQty         bonus packs (scheme), no VAT, lowers unit cost
     * @param packSize        base units per pack (e.g. 100 tablets per box)
     * @param rate            NPR per pack, before discount and VAT
     * @param discountPercent 0–100
     * @param vatable         from the product's VAT category
     * @param vatRatePercent  the rate in force when the document is posted (stored on the line)
     */
    record LineInput(BigDecimal qty, BigDecimal freeQty, BigDecimal packSize, BigDecimal rate,
                     BigDecimal discountPercent, boolean vatable, BigDecimal vatRatePercent) {}

    record LineAmounts(BigDecimal gross, BigDecimal discount, BigDecimal net, BigDecimal vat, BigDecimal total,
                       Qty receivedBaseQty, BigDecimal unitCost) {}

    record Totals(BigDecimal gross, BigDecimal discount, BigDecimal net, BigDecimal vat, BigDecimal total) {
        static final Totals ZERO = new Totals(money(0), money(0), money(0), money(0), money(0));

        Totals plus(LineAmounts l) {
            return new Totals(gross.add(l.gross()), discount.add(l.discount()), net.add(l.net()), vat.add(l.vat()),
                    total.add(l.total()));
        }
    }

    private PurchaseLineMath() {}

    static List<String> violations(LineInput in) {
        List<String> out = new ArrayList<>();
        if (in.qty() == null || in.qty().signum() < 0) out.add(QTY_INVALID);
        if (in.freeQty() != null && in.freeQty().signum() < 0) out.add(FREE_QTY_INVALID);
        if (out.isEmpty() && in.qty().add(orZero(in.freeQty())).signum() == 0) out.add(NOTHING_RECEIVED);
        if (in.packSize() == null || in.packSize().signum() <= 0) out.add(PACK_SIZE_INVALID);
        if (in.rate() == null || in.rate().signum() < 0 || in.rate().stripTrailingZeros().scale() > 4) out.add(RATE_INVALID);
        BigDecimal d = orZero(in.discountPercent());
        if (d.signum() < 0 || d.compareTo(HUNDRED) > 0) out.add(DISCOUNT_INVALID);
        BigDecimal v = in.vatRatePercent();
        if (v == null || v.signum() < 0 || v.compareTo(HUNDRED) > 0) out.add(VAT_RATE_INVALID);
        return out;
    }

    /** @throws IllegalArgumentException if {@link #violations} isn't empty — callers check first. */
    static LineAmounts amounts(LineInput in) {
        if (!violations(in).isEmpty()) throw new IllegalArgumentException("invalid purchase line: " + violations(in));

        BigDecimal gross = round2(in.qty().multiply(in.rate()));
        BigDecimal discount = round2(gross.multiply(orZero(in.discountPercent())).divide(HUNDRED));
        BigDecimal net = gross.subtract(discount);
        BigDecimal vat = in.vatable() ? round2(net.multiply(in.vatRatePercent()).divide(HUNDRED)) : money(0);
        BigDecimal total = net.add(vat);

        BigDecimal receivedPacks = in.qty().add(orZero(in.freeQty()));
        BigDecimal received = receivedPacks.multiply(in.packSize());
        BigDecimal unitCost = net.divide(received, 4, RoundingMode.HALF_UP);
        return new LineAmounts(gross, discount, net, vat, total, new Qty(received.stripTrailingZeros()), unitCost);
    }

    private static BigDecimal round2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(long value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}