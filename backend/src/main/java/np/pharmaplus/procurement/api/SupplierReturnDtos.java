package np.pharmaplus.procurement.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** ADR-024 R9–R11. qty is in the receipt line's pack. Amounts are cost without VAT. */
public final class SupplierReturnDtos {

    private SupplierReturnDtos() {}

    public record SupplierReturnLineRequest(Long goodsReceiptLineId, BigDecimal qty, Long fromLocationId) {}

    public record CreateSupplierReturnRequest(Long goodsReceiptId, @Size(max = 200) String reason,
                                              List<SupplierReturnLineRequest> lines) {}

    public record UpdateSupplierReturnRequest(@Size(max = 200) String reason, List<SupplierReturnLineRequest> lines,
                                              @NotNull Long version) {}

    public record SupplierReturnLineView(long id, int lineNo, long goodsReceiptLineId, long productId, String productName,
                                         String packName, String batchNo, LocalDate expiryDate, BigDecimal qty,
                                         BigDecimal baseQty, BigDecimal unitCost, BigDecimal amount, long fromLocationId,
                                         String fromLocationName) {}

    public record SupplierReturnView(long id, String docNo, SupplierReturnStatus status, long locationId, long goodsReceiptId,
                                     String goodsReceiptDocNo, long supplierId, String supplierName, String reason,
                                     BigDecimal totalAmount, LocalDate returnDate, String createdBy, Instant createdAt,
                                     String postedBy, Instant postedAt, long version, List<SupplierReturnLineView> lines) {}

    public record SupplierReturnSummary(long id, String docNo, SupplierReturnStatus status, String supplierName,
                                        String goodsReceiptDocNo, BigDecimal totalAmount, String createdBy, Instant createdAt) {}

    public record SupplierReturnPage(List<SupplierReturnSummary> items, int page, int size, long total) {}

    /** On-hand figures are in the receipt line's pack. */
    public record ReturnableReceiptLine(long goodsReceiptLineId, int lineNo, long productId, String productName,
                                        String packName, BigDecimal packSize, long batchId, String batchNo,
                                        LocalDate expiryDate, BigDecimal receivedQty, BigDecimal returnedQty,
                                        BigDecimal returnableQty, BigDecimal unitCost, BigDecimal onHandHere,
                                        BigDecimal onHandQuarantine) {}

    public record ReturnableReceiptView(long goodsReceiptId, String docNo, long supplierId, String supplierName,
                                        Long quarantineLocationId, List<ReturnableReceiptLine> lines) {}
}