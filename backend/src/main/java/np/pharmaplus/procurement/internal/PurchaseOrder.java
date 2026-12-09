package np.pharmaplus.procurement.internal;

import jakarta.persistence.*;
import np.pharmaplus.procurement.api.PurchaseOrderStatus;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "purchase_order")
class PurchaseOrder extends BaseEntity {

    @Nationalized
    private String docNo;

    @Column(nullable = false, updatable = false)
    private long companyId;

    @Column(nullable = false, updatable = false)
    private long locationId;

    @Column(nullable = false)
    private long supplierId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PurchaseOrderStatus status;

    private LocalDate orderDate;
    private LocalDate expectedDate;

    @Nationalized
    private String note;

    private Instant orderedAt;
    private String orderedBy;
    private Instant closedAt;
    private String closedBy;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo")
    private List<PurchaseOrderLine> lines = new ArrayList<>();

    protected PurchaseOrder() {}

    PurchaseOrder(long companyId, long locationId) {
        this.companyId = companyId;
        this.locationId = locationId;
        this.status = PurchaseOrderStatus.DRAFT;
    }

    void setHeader(long supplierId, LocalDate expectedDate, String note) {
        this.supplierId = supplierId;
        this.expectedDate = expectedDate;
        this.note = note;
    }

    void addLine(int lineNo, PurchaseOrderLine.Data data) {
        lines.add(new PurchaseOrderLine(this, lineNo, data));
    }

    void order(String docNo, LocalDate orderDate, String by, Instant at) {
        this.docNo = docNo;
        this.orderDate = orderDate;
        this.orderedBy = by;
        this.orderedAt = at;
        this.status = PurchaseOrderStatus.ORDERED;
    }

    void end(PurchaseOrderStatus to, String by, Instant at) {      // CANCELLED or CLOSED
        this.status = to;
        this.closedBy = by;
        this.closedAt = at;
    }

    /** Set only by a posted goods receipt. */
    void markReceived(boolean complete) { status = complete ? PurchaseOrderStatus.RECEIVED : PurchaseOrderStatus.PARTIAL; }

    String getDocNo() { return docNo; }
    long getCompanyId() { return companyId; }
    long getLocationId() { return locationId; }
    long getSupplierId() { return supplierId; }
    PurchaseOrderStatus getStatus() { return status; }
    LocalDate getOrderDate() { return orderDate; }
    LocalDate getExpectedDate() { return expectedDate; }
    String getNote() { return note; }
    Instant getOrderedAt() { return orderedAt; }
    String getOrderedBy() { return orderedBy; }
    Instant getClosedAt() { return closedAt; }
    String getClosedBy() { return closedBy; }
    List<PurchaseOrderLine> getLines() { return lines; }
}