package np.pharmaplus.inventory.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** ADR-025 T5. Requests are in packs; carried / outstanding / available are base units. */
public final class RequisitionDtos {

    private RequisitionDtos() {}

    public record RequisitionLineRequest(Long productId, Long packUnitId, BigDecimal qty) {}

    public record CreateRequisitionRequest(Long supplyingLocationId, @Size(max = 200) String note,
                                           List<RequisitionLineRequest> lines) {}

    /** lines optional: none = fill everything outstanding (as far as stock allows). baseQty per line caps it. */
    public record FillLineRequest(Long lineId, BigDecimal baseQty) {}

    public record FillRequest(List<FillLineRequest> lines, @NotNull Long version) {}

    public record RequisitionLineView(long id, int lineNo, long productId, String productCode, String productName,
                                      long packUnitId, String packName, BigDecimal packSize, BigDecimal qty, BigDecimal baseQty,
                                      BigDecimal carried, BigDecimal outstanding, BigDecimal availableAtSupplier) {}

    public record CarryingTransfer(long id, String docNo, TransferStatus status) {}

    public record RequisitionView(long id, String docNo, RequisitionStatus status, long requestingLocationId,
                                  String requestingLocationName, long supplyingLocationId, String supplyingLocationName,
                                  String note, String createdBy, Instant createdAt, long version,
                                  List<RequisitionLineView> lines, List<CarryingTransfer> transfers) {}

    public record RequisitionSummary(long id, String docNo, RequisitionStatus status, String requestingLocationName,
                                     String supplyingLocationName, int lineCount, String createdBy, Instant createdAt) {}

    public record RequisitionPage(List<RequisitionSummary> items, int page, int size, long total) {}
}