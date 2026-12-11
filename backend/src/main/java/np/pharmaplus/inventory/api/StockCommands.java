package np.pharmaplus.inventory.api;

import np.pharmaplus.shared.domain.Qty;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Inputs and results of StockService. All quantities in base units. */
public final class StockCommands {

    private StockCommands() {}

    /** What caused a movement (ledger doc_type/doc_id/doc_line_id). */
    public record DocRef(String docType, Long docId, Long docLineId) {
        public static DocRef of(String docType) { return new DocRef(docType, null, null); }
    }

    /** batchNo null/blank: medicines are refused; other kinds get AUTO-yyyyMMdd-n (S7). */
    public record Receive(long locationId, long productId, String batchNo, LocalDate mfgDate, LocalDate expiryDate,
                          Qty qty, MovementType type, DocRef doc, String reason) {}

    public record Issue(long locationId, long batchId, Qty qty, MovementType type, DocRef doc, String reason) {}

    public record Transfer(long fromLocationId, long toLocationId, long batchId, Qty qty, DocRef doc, String reason) {}

    public record Result(long batchId, String batchNo, Qty balanceAfter) {}

    public record TransferResult(long batchId, Qty fromBalanceAfter, Qty toBalanceAfter) {}

    /** ADR-022 P5. Per BASE unit, 4 decimals. unitCost: landed cost without recoverable VAT. mrp: label price. Null = unknown. */
    public record Valuation(BigDecimal unitCost, BigDecimal mrp) {}

    /** ADR-024 R7: put units back into a known batch at a location (the shop, or the branch's quarantine). */
    public record ReturnIn(long locationId, long batchId, Qty qty, MovementType type, DocRef doc, String reason) {}
}