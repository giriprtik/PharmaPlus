package np.pharmaplus.procurement.internal;

import jakarta.persistence.*;
import np.pharmaplus.procurement.api.GoodsReceiptStatus;
import np.pharmaplus.procurement.internal.PurchaseLineMath.Totals;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "goods_receipt")
class GoodsReceipt extends BaseEntity {

    @Nationalized private String docNo;
    @Column(nullable = false, updatable = false) private long companyId;
    @Column(nullable = false, updatable = false) private long locationId;
    @Column(nullable = false) private long supplierId;
    private Long purchaseOrderId;
    @Nationalized @Column(nullable = false) private String supplierInvoiceNo;
    @Column(nullable = false) private LocalDate supplierInvoiceDate;
    private LocalDate receivedDate;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private GoodsReceiptStatus status;
    @Column(precision = 19, scale = 4) private BigDecimal vatRate;
    @Column(precision = 19, scale = 4) private BigDecimal grossAmount;
    @Column(precision = 19, scale = 4) private BigDecimal discountAmount;
    @Column(precision = 19, scale = 4) private BigDecimal netAmount;
    @Column(precision = 19, scale = 4) private BigDecimal vatAmount;
    @Column(precision = 19, scale = 4) private BigDecimal totalAmount;
    @Nationalized private String note;
    private Instant postedAt;
    private String postedBy;
    private Instant cancelledAt;
    private String cancelledBy;

    @OneToMany(mappedBy = "receipt", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo")
    private List<GoodsReceiptLine> lines = new ArrayList<>();

    protected GoodsReceipt() {}

    GoodsReceipt(long companyId, long locationId) {
        this.companyId = companyId;
        this.locationId = locationId;
        this.status = GoodsReceiptStatus.DRAFT;
    }

    void setHeader(long supplierId, Long purchaseOrderId, String invoiceNo, LocalDate invoiceDate, String note) {
        this.supplierId = supplierId;
        this.purchaseOrderId = purchaseOrderId;
        this.supplierInvoiceNo = invoiceNo;
        this.supplierInvoiceDate = invoiceDate;
        this.note = note;
    }

    void addLine(int lineNo, GoodsReceiptLine.Data data) {
        lines.add(new GoodsReceiptLine(this, lineNo, data));
    }

    void post(String docNo, LocalDate receivedDate, BigDecimal vatRate, Totals totals, String by, Instant at) {
        this.docNo = docNo;
        this.receivedDate = receivedDate;
        this.vatRate = vatRate;
        this.grossAmount = totals.gross();
        this.discountAmount = totals.discount();
        this.netAmount = totals.net();
        this.vatAmount = totals.vat();
        this.totalAmount = totals.total();
        this.postedBy = by;
        this.postedAt = at;
        this.status = GoodsReceiptStatus.POSTED;
    }

    void cancel(String by, Instant at) {
        this.cancelledBy = by;
        this.cancelledAt = at;
        this.status = GoodsReceiptStatus.CANCELLED;
    }

    String getDocNo() { return docNo; }
    long getCompanyId() { return companyId; }
    long getLocationId() { return locationId; }
    long getSupplierId() { return supplierId; }
    Long getPurchaseOrderId() { return purchaseOrderId; }
    String getSupplierInvoiceNo() { return supplierInvoiceNo; }
    LocalDate getSupplierInvoiceDate() { return supplierInvoiceDate; }
    LocalDate getReceivedDate() { return receivedDate; }
    GoodsReceiptStatus getStatus() { return status; }
    BigDecimal getVatRate() { return vatRate; }
    BigDecimal getGrossAmount() { return grossAmount; }
    BigDecimal getDiscountAmount() { return discountAmount; }
    BigDecimal getNetAmount() { return netAmount; }
    BigDecimal getVatAmount() { return vatAmount; }
    BigDecimal getTotalAmount() { return totalAmount; }
    String getNote() { return note; }
    Instant getPostedAt() { return postedAt; }
    String getPostedBy() { return postedBy; }
    List<GoodsReceiptLine> getLines() { return lines; }
}