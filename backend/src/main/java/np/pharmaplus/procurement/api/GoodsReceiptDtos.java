package np.pharmaplus.procurement.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import np.pharmaplus.procurement.api.PurchaseOrderDtos.Amounts;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class GoodsReceiptDtos {

    private GoodsReceiptDtos() {}

    /** Packs of the chosen pack; rate and mrp per pack. purchaseOrderLineId only when receiving against the order. */
    public record ReceiptLineRequest(Long purchaseOrderLineId, Long productId, Long packUnitId, String batchNo,
                                     LocalDate mfgDate, LocalDate expiryDate, BigDecimal mrp, BigDecimal qty,
                                     BigDecimal freeQty, BigDecimal rate, BigDecimal discountPercent) {}

    public record CreateReceiptRequest(Long supplierId, Long purchaseOrderId, String supplierInvoiceNo,
                                       LocalDate supplierInvoiceDate, @Size(max = 500) String note,
                                       List<ReceiptLineRequest> lines) {}

    public record UpdateReceiptRequest(Long supplierId, Long purchaseOrderId, String supplierInvoiceNo,
                                       LocalDate supplierInvoiceDate, @Size(max = 500) String note,
                                       List<ReceiptLineRequest> lines, @NotNull Long version) {}

    public record ReceiptLineView(long id, int lineNo, Long purchaseOrderLineId, long productId, String productCode,
                                  String productName, long packUnitId, String packName, BigDecimal packSize,
                                  boolean vatable, String batchNo, LocalDate mfgDate, LocalDate expiryDate, BigDecimal mrp,
                                  BigDecimal qty, BigDecimal freeQty, BigDecimal rate, BigDecimal discountPercent,
                                  BigDecimal receivedBaseQty, BigDecimal unitCost, Long batchId, Amounts amounts) {}

    /** Drafts show amounts at the current VAT rate; posted receipts show what was stored. */
    public record ReceiptView(long id, String docNo, GoodsReceiptStatus status, long locationId, long supplierId,
                              String supplierName, String supplierPan, Long purchaseOrderId, String purchaseOrderNo,
                              String supplierInvoiceNo, LocalDate supplierInvoiceDate, LocalDate receivedDate,
                              BigDecimal vatRatePercent, String note, String createdBy, Instant createdAt,
                              String postedBy, Instant postedAt, long version, List<ReceiptLineView> lines,
                              Amounts totals) {}

    public record ReceiptSummary(long id, String docNo, GoodsReceiptStatus status, long supplierId, String supplierName,
                                 String supplierInvoiceNo, LocalDate supplierInvoiceDate, LocalDate receivedDate,
                                 BigDecimal totalAmount, String createdBy, Instant createdAt, long version) {}
}