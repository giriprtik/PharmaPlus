package np.pharmaplus.sales.internal;

import np.pharmaplus.sales.internal.SaleMath.Method;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/** ADR-024 R3/R4/R6. Pure: no Spring, no database. Money 2 dp, quantities in base units. */
final class ReturnMath {

    static final String NO_REFUND = "NO_REFUND";
    static final String REFUND_INVALID = "REFUND_INVALID";
    static final String REFUND_MISMATCH = "REFUND_MISMATCH";
    static final String REFUND_EXCEEDS_TENDER = "REFUND_EXCEEDS_TENDER";

    private ReturnMath() {}

    /** The money of one invoice line (or what has been returned from it so far). */
    record Amounts(BigDecimal baseQty, BigDecimal gross, BigDecimal net, BigDecimal vat) {
        static final Amounts ZERO = new Amounts(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        Amounts plus(Amounts o) {
            return new Amounts(baseQty.add(o.baseQty), gross.add(o.gross), net.add(o.net), vat.add(o.vat));
        }
    }

    /** One returned line's money. taxable = net − vat on vatable lines, else 0; discount = gross − net. */
    record Share(BigDecimal baseQty, BigDecimal gross, BigDecimal discount, BigDecimal taxable, BigDecimal vat, BigDecimal net) {}

    record Refund(Method method, BigDecimal amount) {}

    /** R4: pro rata by base quantity; the last return of a line takes exactly what is left. */
    static Share share(Amounts sold, Amounts returnedBefore, BigDecimal baseQty, boolean vatable) {
        if (baseQty == null || baseQty.signum() <= 0) throw new IllegalArgumentException("Return quantity must be positive");
        BigDecimal after = returnedBefore.baseQty().add(baseQty);
        int cmp = after.compareTo(sold.baseQty());
        if (cmp > 0) throw new IllegalArgumentException("Returning more than was sold");
        BigDecimal gross, net, vat;
        if (cmp == 0) {
            gross = sold.gross().subtract(returnedBefore.gross());
            net = sold.net().subtract(returnedBefore.net());
            vat = sold.vat().subtract(returnedBefore.vat());
        } else {
            gross = proRata(sold.gross(), baseQty, sold.baseQty());
            net = proRata(sold.net(), baseQty, sold.baseQty());
            vat = proRata(sold.vat(), baseQty, sold.baseQty());
        }
        return new Share(baseQty, gross, gross.subtract(net), vatable ? net.subtract(vat) : BigDecimal.ZERO.setScale(2), vat, net);
    }

    /** R3: on the last day of the window it is still inside. */
    static boolean withinWindow(LocalDate invoiceDate, LocalDate today, int days) {
        return !today.isAfter(invoiceDate.plusDays(days));
    }

    /** R6. refundable: per method, what it paid less what it already refunded (cash also less change given). */
    static List<String> refundViolations(List<Refund> refunds, BigDecimal total, Map<Method, BigDecimal> refundable) {
        List<String> out = new ArrayList<>();
        if (refunds == null || refunds.isEmpty()) {
            if (total.signum() > 0) out.add(NO_REFUND);
            return out;
        }
        Map<Method, BigDecimal> byMethod = new EnumMap<>(Method.class);
        BigDecimal sum = BigDecimal.ZERO;
        for (Refund r : refunds) {
            if (r.method() == null || r.amount() == null || r.amount().signum() <= 0 || r.amount().scale() > 2) {
                if (!out.contains(REFUND_INVALID)) out.add(REFUND_INVALID);
                continue;
            }
            byMethod.merge(r.method(), r.amount(), BigDecimal::add);
            sum = sum.add(r.amount());
        }
        if (!out.isEmpty()) return out;
        if (sum.compareTo(total) != 0) out.add(REFUND_MISMATCH);
        byMethod.forEach((m, amount) -> {
            if (m != Method.CASH && amount.compareTo(refundable.getOrDefault(m, BigDecimal.ZERO)) > 0
                    && !out.contains(REFUND_EXCEEDS_TENDER)) {
                out.add(REFUND_EXCEEDS_TENDER);
            }
        });
        return out;
    }

    /** R6: what the UI proposes — card, then QR, up to what each can take back; the rest in cash. */
    static List<Refund> proposal(BigDecimal total, Map<Method, BigDecimal> refundable) {
        List<Refund> out = new ArrayList<>();
        BigDecimal left = total;
        for (Method m : List.of(Method.CARD, Method.QR)) {
            BigDecimal take = left.min(refundable.getOrDefault(m, BigDecimal.ZERO));
            if (take.signum() > 0) {
                out.add(new Refund(m, take));
                left = left.subtract(take);
            }
        }
        if (left.signum() > 0) out.add(new Refund(Method.CASH, left));
        return out;
    }

    private static BigDecimal proRata(BigDecimal amount, BigDecimal part, BigDecimal whole) {
        return amount.multiply(part).divide(whole, 2, RoundingMode.HALF_UP);
    }
}