package np.pharmaplus.inventory.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Read side of inventory. Quantities in base units (JSON numbers). */
public final class InventoryDtos {

    private InventoryDtos() {}

    public record PageView<T>(List<T> items, int page, int size, long total) {}

    /** One product in stock at a location. nearestExpiry/expiryState: its soonest batch (may already be EXPIRED). */
    public record StockRow(long productId, String productCode, String productName, String localName, String baseUnitCode,
                           BigDecimal onHand, BigDecimal available, int batchCount, LocalDate nearestExpiry,
                           ExpiryState expiryState) {}

    public record BatchRow(long batchId, String batchNo, boolean autoNumber, LocalDate mfgDate, LocalDate expiryDate,
                           ExpiryState expiryState, BatchStatus status, BigDecimal onHand, BigDecimal available) {}

    public record ExpiringRow(long batchId, String batchNo, LocalDate expiryDate, ExpiryState expiryState, BatchStatus status,
                              long productId, String productCode, String productName, String baseUnitCode, BigDecimal onHand) {}

    /** One ledger row. batchBalanceAfter is that batch's balance at this location after the row. */
    public record CardRow(long id, Instant at, String by, MovementType type, String batchNo, BigDecimal qtyIn,
                          BigDecimal qtyOut, BigDecimal batchBalanceAfter, String docType, Long docId, String reason) {}

    public record FefoLineView(long batchId, String batchNo, LocalDate expiryDate, ExpiryState expiryState, BigDecimal qty) {}

    public record FefoPlanView(BigDecimal requested, BigDecimal covered, boolean complete, List<FefoLineView> lines) {}

    /** A location the caller may view stock at (inventory.read covers it). */
    public record LocationOption(long id, String code, String name, String type, long branchId, String branchName,
        long companyId, String companyName, boolean allowsSale) {}
}