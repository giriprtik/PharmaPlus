package np.pharmaplus.inventory.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class StockDocumentDtos {

    private StockDocumentDtos() {}

    /** Opening: batchNo (+dates), no batchId. Adjustment: batchId, no batch details. */
    public record LineRequest(Long productId, Long batchId, String batchNo, LocalDate mfgDate, LocalDate expiryDate,
                              Direction direction, BigDecimal qty, AdjustmentReason reason, String note) {}

    public record CreateRequest(StockDocumentType type, String note, List<LineRequest> lines) {}

    public record UpdateRequest(Integer version, String note, List<LineRequest> lines) {}

    public record VersionRequest(Integer version) {}

    public record RejectRequest(Integer version, String reason) {}

    public record LineView(int lineNo, long productId, String productCode, String productName, Long batchId,
        String batchNo, LocalDate mfgDate, LocalDate expiryDate, Direction direction, BigDecimal qty,
        AdjustmentReason reason, String note) {}

    public record StockDocumentView(long id, StockDocumentType type, String docNo, StockDocumentStatus status,
                                    long locationId, String note, String createdBy, Instant createdAt,
                                    String submittedBy, Instant submittedAt, String decidedBy, Instant decidedAt,
                                    String rejectReason, long version, List<LineView> lines) {}

    public record StockDocumentSummary(long id, StockDocumentType type, String docNo, StockDocumentStatus status,
                                       String createdBy, Instant createdAt, String submittedBy, String decidedBy,
                                       long version) {}
}