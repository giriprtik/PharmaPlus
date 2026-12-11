package np.pharmaplus.procurement.internal;

import jakarta.persistence.*;
import np.pharmaplus.procurement.api.SupplierReturnStatus;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "supplier_return")
class SupplierReturn extends BaseEntity {

    @Nationalized private String docNo;
    private long companyId;
    private long branchId;
    private long locationId;
    private long goodsReceiptId;
    private long supplierId;
    @Enumerated(EnumType.STRING) private SupplierReturnStatus status = SupplierReturnStatus.DRAFT;
    @Nationalized private String reason;
    private LocalDate returnDate;
    @Column(precision = 19, scale = 4) private BigDecimal totalAmount;
    @Nationalized private String postedBy;
    private Instant postedAt;

    @OneToMany(mappedBy = "supplierReturn", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo")
    private List<SupplierReturnLine> lines = new ArrayList<>();

    protected SupplierReturn() {}

    SupplierReturn(long companyId, long branchId, long locationId, long goodsReceiptId, long supplierId, String reason) {
        this.companyId = companyId;
        this.branchId = branchId;
        this.locationId = locationId;
        this.goodsReceiptId = goodsReceiptId;
        this.supplierId = supplierId;
        this.reason = reason;
    }

    void setReason(String reason) { this.reason = reason; }

    void clearLines() { lines.clear(); }

    void addLine(SupplierReturnLine.Data d) { lines.add(new SupplierReturnLine(this, lines.size() + 1, d)); }

    void post(String docNo, LocalDate date, String by, Instant at, BigDecimal total) {
        this.docNo = docNo;
        this.returnDate = date;
        this.postedBy = by;
        this.postedAt = at;
        this.totalAmount = total;
        this.status = SupplierReturnStatus.POSTED;
    }

    void cancel() { this.status = SupplierReturnStatus.CANCELLED; }

    String getDocNo() { return docNo; }
    long getCompanyId() { return companyId; }
    long getBranchId() { return branchId; }
    long getLocationId() { return locationId; }
    long getGoodsReceiptId() { return goodsReceiptId; }
    long getSupplierId() { return supplierId; }
    SupplierReturnStatus getStatus() { return status; }
    String getReason() { return reason; }
    LocalDate getReturnDate() { return returnDate; }
    BigDecimal getTotalAmount() { return totalAmount; }
    String getPostedBy() { return postedBy; }
    Instant getPostedAt() { return postedAt; }
    List<SupplierReturnLine> getLines() { return lines; }
}