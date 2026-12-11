package np.pharmaplus.inventory.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** ADR-025. All quantities are base units (as on the stock page). */
public final class TransferDtos {

    private TransferDtos() {}

    public record VersionRequest(@NotNull Long version) {}

    public record TransferLineRequest(Long batchId, BigDecimal qty) {}

    public record CreateTransferRequest(Long toLocationId, @Size(max = 200) String note, List<TransferLineRequest> lines) {}

    public record UpdateTransferRequest(@Size(max = 200) String note, List<TransferLineRequest> lines, @NotNull Long version) {}

    public record ReceiveLineRequest(Long lineId, BigDecimal receivedQty) {}

    public record ReceiveRequest(List<ReceiveLineRequest> lines, @NotNull Long version) {}

    /** discrepancy*: null when the line arrived exactly. */
    public record TransferLineView(long id, int lineNo, long productId, String productCode, String productName, long batchId,
                                   String batchNo, LocalDate expiryDate, BigDecimal qty, BigDecimal receivedQty,
                                   Long discrepancyId, String discrepancyKind, BigDecimal discrepancyQty,
                                   String discrepancyStatus) {}

    public record TransferView(long id, String docNo, TransferKind kind, TransferStatus status, long fromLocationId,
                               String fromLocationName, long toLocationId, String toLocationName, Long transitLocationId,
                               Long requisitionId, String note, String createdBy, Instant createdAt, String dispatchedBy,
                               Instant dispatchedAt, String receivedBy, Instant receivedAt, long version,
                               List<TransferLineView> lines) {}

    public record TransferSummary(long id, String docNo, TransferKind kind, TransferStatus status, String fromLocationName,
                                  String toLocationName, int lineCount, String createdBy, Instant createdAt) {}

    public record TransferPage(List<TransferSummary> items, int page, int size, long total) {}

    /** resolution: FOUND / WRITTEN_OFF for SHORT; ACCEPTED / REJECTED for EXCESS. */
    public record ProposeRequest(String resolution, @Size(max = 200) String note, @NotNull Long version) {}

    public record ConfirmRequest(@NotNull Long version) {}

    public record DiscrepancyView(long id, long transferId, String transferDocNo, String fromLocationName, long toLocationId,
                                    long lineId, long productId, String productName, long batchId, String batchNo,
                                    String kind, BigDecimal qty, String status, String proposedResolution, String proposedBy,
                                    Instant proposedAt, String confirmedBy, Instant confirmedAt, String note, long version) {}
}