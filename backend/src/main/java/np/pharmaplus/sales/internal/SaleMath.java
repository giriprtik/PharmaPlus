package np.pharmaplus.sales.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * ADR-023 S4–S8 without I/O. Prices are VAT-inclusive (MRP); VAT is backed out of the net per line.
 * Every amount rounds half-up to the paisa per line; totals add rounded lines.
 */
final class SaleMath {

    static final String QTY_INVALID = "QTY_INVALID";
    static final String DISCOUNT_INVALID = "DISCOUNT_INVALID";
    static final String NO_MRP = "NO_MRP";
    static final String NO_PAYMENT = "NO_PAYMENT";
    static final String PAYMENT_INVALID = "PAYMENT_INVALID";
    static final String UNDERPAID = "UNDERPAID";
    static final String CHANGE_WITHOUT_CASH = "CHANGE_WITHOUT_CASH";

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    enum Method { CASH, CARD, QR }

    /**
     * One batch-wise line. mrpPerBase/unitCostPerBase come from the batch (4 dp); qty is in packs of packSize base units.
     */
    record LineInput(BigDecimal mrpPerBase, BigDecimal packSize, BigDecimal qty, BigDecimal discountPercent,
                     boolean vatable, BigDecimal vatRatePercent, BigDecimal unitCostPerBase) {}

    record LineAmounts(BigDecimal unitPrice, BigDecimal baseQty, BigDecimal gross, BigDecimal discount, BigDecimal net,
                       BigDecimal taxable, BigDecimal vat, BigDecimal exempt, BigDecimal unitCost, BigDecimal cost,
                       boolean belowCost) {}

    record Totals(BigDecimal gross, BigDecimal discount, BigDecimal taxable, BigDecimal vat, BigDecimal exempt,
                  BigDecimal total, BigDecimal cost) {
        static final Totals ZERO = new Totals(money(0), money(0), money(0), money(0), money(0), money(0), money(0));

        /** cost stays known only while every line's cost is known (F85: opening stock may have none). */
        Totals plus(LineAmounts l) {
            return new Totals(gross.add(l.gross()), discount.add(l.discount()), taxable.add(l.taxable()), vat.add(l.vat()),
                    exempt.add(l.exempt()), total.add(l.net()), cost == null || l.cost() == null ? null : cost.add(l.cost()));
        }
    }

    record Tender(Method method, BigDecimal amount) {}

    record Payment(BigDecimal paid, BigDecimal change) {}

    private SaleMath() {}

    static List<String> violations(LineInput in) {
        List<String> out = new ArrayList<>();
        if (in.mrpPerBase() == null) out.add(NO_MRP);
        if (in.qty() == null || in.qty().signum() <= 0 || in.packSize() == null || in.packSize().signum() <= 0
                || in.qty().multiply(in.packSize()).stripTrailingZeros().scale() > 3) out.add(QTY_INVALID);
        BigDecimal d = orZero(in.discountPercent());
        if (d.signum() < 0 || d.compareTo(HUNDRED) > 0) out.add(DISCOUNT_INVALID);
        return out;
    }

    /** @throws IllegalArgumentException if {@link #violations} isn't empty — callers check first. */
    static LineAmounts amounts(LineInput in) {
        if (!violations(in).isEmpty()) throw new IllegalArgumentException("invalid sale line: " + violations(in));

        BigDecimal unitPrice = round2(in.mrpPerBase().multiply(in.packSize()));          // per pack, never above MRP
        BigDecimal baseQty = in.qty().multiply(in.packSize()).stripTrailingZeros();
        BigDecimal gross = round2(unitPrice.multiply(in.qty()));
        BigDecimal discount = round2(gross.multiply(orZero(in.discountPercent())).divide(HUNDRED));
        BigDecimal net = gross.subtract(discount);
        BigDecimal vat = in.vatable()
                ? net.multiply(in.vatRatePercent()).divide(HUNDRED.add(in.vatRatePercent()), 2, RoundingMode.HALF_UP)
                : money(0);
        BigDecimal taxable = in.vatable() ? net.subtract(vat) : money(0);
        BigDecimal exempt = in.vatable() ? money(0) : net;
        BigDecimal cost = in.unitCostPerBase() == null ? null : round2(in.unitCostPerBase().multiply(baseQty));
        // below cost: what we keep (net without VAT) is less than what the units cost us
        boolean belowCost = cost != null && net.subtract(vat).compareTo(cost) < 0;
        return new LineAmounts(unitPrice, baseQty, gross, discount, net, taxable, vat, exempt, in.unitCostPerBase(), cost,
                belowCost);
    }

    /** S8: paid ≥ total; change only from cash (and never more than the cash given). */
    static List<String> paymentViolations(List<Tender> tenders, BigDecimal total) {
        List<String> out = new ArrayList<>();
        if (tenders == null || tenders.isEmpty()) {
            out.add(NO_PAYMENT);
            return out;
        }
        if (tenders.stream().anyMatch(t -> t.method() == null || t.amount() == null || t.amount().signum() <= 0
                || t.amount().stripTrailingZeros().scale() > 2)) {
            out.add(PAYMENT_INVALID);
            return out;
        }
        BigDecimal paid = sum(tenders, null);
        if (paid.compareTo(total) < 0) out.add(UNDERPAID);
        BigDecimal change = paid.subtract(total);
        if (change.signum() > 0 && change.compareTo(sum(tenders, Method.CASH)) > 0) out.add(CHANGE_WITHOUT_CASH);
        return out;
    }

    static Payment payment(List<Tender> tenders, BigDecimal total) {
        if (!paymentViolations(tenders, total).isEmpty()) throw new IllegalArgumentException("invalid payment");
        BigDecimal paid = sum(tenders, null).setScale(2, RoundingMode.UNNECESSARY);
        return new Payment(paid, paid.subtract(total));
    }

    private static BigDecimal sum(List<Tender> tenders, Method only) {
        return tenders.stream().filter(t -> only == null || t.method() == only).map(Tender::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal round2(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal money(long v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal orZero(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}