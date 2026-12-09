package np.pharmaplus.inventory.api;

import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.shared.domain.Qty;

import java.time.LocalDate;
import java.util.List;

/**
 * First-expiry-first-out across a product's batches at one location (ADR-021). Eligible: AVAILABLE, not expired
 * (Nepal date), available > 0. Order: expiry ascending, no-expiry last, then batch id (receipt order).
 */
public interface FefoAllocator {

    record Line(long batchId, String batchNo, LocalDate expiryDate, ExpiryState expiryState, Qty qty) {}

    /** covered ≤ requested; complete() = there is enough. */
    record Plan(Qty requested, Qty covered, List<Line> lines) {
        public boolean complete() { return !covered.isLessThan(requested); }
    }

    /** Read only: what issue() would take right now. */
    Plan plan(long locationId, long productId, Qty qty);

    /** All or nothing: ISSUE movements per batch, or INSUFFICIENT_STOCK (available, requested) and nothing taken. */
    List<Line> issue(long locationId, long productId, Qty qty, DocRef doc, String reason);
}