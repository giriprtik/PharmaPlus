package np.pharmaplus.inventory.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;

/** Read-only batch facts other modules price with (sales): cost and MRP per base unit (ADR-022 P5). */
public interface BatchValues {

    record Value(long batchId, String batchNo, LocalDate expiryDate, BigDecimal unitCost, BigDecimal mrp) {}

    Map<Long, Value> of(Collection<Long> batchIds);
}