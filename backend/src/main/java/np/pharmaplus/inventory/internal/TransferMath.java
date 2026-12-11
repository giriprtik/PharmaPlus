package np.pharmaplus.inventory.internal;

import java.math.BigDecimal;
import java.util.List;

/** ADR-025 T3/T5. Pure: base units throughout. */
final class TransferMath {

    enum Kind { SHORT, EXCESS }
    enum RequisitionStatus { OPEN, PARTIAL, FILLED }

    private TransferMath() {}

    /** What a receipt does with one line: move min(sent, received) out of transit; record the difference. */
    record Arrival(BigDecimal moved, Kind discrepancy, BigDecimal discrepancyQty) {
        boolean clean() { return discrepancy == null; }
    }

    static Arrival arrival(BigDecimal sent, BigDecimal received) {
        if (sent == null || sent.signum() <= 0) throw new IllegalArgumentException("Nothing was sent");
        if (received == null || received.signum() < 0) throw new IllegalArgumentException("Received must be zero or more");
        int cmp = received.compareTo(sent);
        if (cmp == 0) return new Arrival(sent, null, BigDecimal.ZERO);
        return cmp < 0
                ? new Arrival(received, Kind.SHORT, sent.subtract(received))
                : new Arrival(sent, Kind.EXCESS, received.subtract(sent));
    }

    /** T5: from what each line asked for and what non-cancelled transfers carry for it. */
    static RequisitionStatus requisitionStatus(List<BigDecimal> requested, List<BigDecimal> carried) {
        if (requested.size() != carried.size()) throw new IllegalArgumentException("One carried amount per requested line");
        boolean any = false, all = true;
        for (int i = 0; i < requested.size(); i++) {
            BigDecimal c = carried.get(i) == null ? BigDecimal.ZERO : carried.get(i);
            if (c.signum() > 0) any = true;
            if (c.compareTo(requested.get(i)) < 0) all = false;
        }
        return all ? RequisitionStatus.FILLED : any ? RequisitionStatus.PARTIAL : RequisitionStatus.OPEN;
    }

    /** T5: what is still to send for one requested line (never negative). */
    static BigDecimal outstanding(BigDecimal requested, BigDecimal carried) {
        BigDecimal left = requested.subtract(carried == null ? BigDecimal.ZERO : carried);
        return left.signum() > 0 ? left : BigDecimal.ZERO;
    }
}