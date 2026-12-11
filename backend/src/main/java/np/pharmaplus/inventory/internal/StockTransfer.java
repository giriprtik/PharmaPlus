package np.pharmaplus.inventory.internal;

import jakarta.persistence.*;
import np.pharmaplus.inventory.api.TransferKind;
import np.pharmaplus.inventory.api.TransferStatus;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "stock_transfer")
class StockTransfer extends BaseEntity {

    @Nationalized private String docNo;
    private long companyId;
    @Enumerated(EnumType.STRING) private TransferKind kind;
    @Enumerated(EnumType.STRING) private TransferStatus status = TransferStatus.DRAFT;
    private long fromLocationId;
    private long toLocationId;
    private Long transitLocationId;
    @Column(name = "stock_requisition_id") private Long requisitionId;
    @Nationalized private String note;
    @Nationalized private String dispatchedBy;
    private Instant dispatchedAt;
    @Nationalized private String receivedBy;
    private Instant receivedAt;

    @OneToMany(mappedBy = "transfer", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo")
    private List<StockTransferLine> lines = new ArrayList<>();

    protected StockTransfer() {}

    StockTransfer(long companyId, TransferKind kind, long fromLocationId, long toLocationId, Long requisitionId, String note) {
        this.companyId = companyId;
        this.kind = kind;
        this.fromLocationId = fromLocationId;
        this.toLocationId = toLocationId;
        this.requisitionId = requisitionId;
        this.note = note;
    }

    void setNote(String note) { this.note = note; }
    void clearLines() { lines.clear(); }

    StockTransferLine addLine(long productId, long batchId, BigDecimal qty, Long requisitionLineId) {
        StockTransferLine line = new StockTransferLine(this, lines.size() + 1, productId, batchId, qty, requisitionLineId);
        lines.add(line);
        return line;
    }

    void post(String docNo) { this.docNo = docNo; this.status = TransferStatus.POSTED; }

    void dispatch(String docNo, long transitLocationId, String by, Instant at) {
        this.docNo = docNo;
        this.transitLocationId = transitLocationId;
        this.dispatchedBy = by;
        this.dispatchedAt = at;
        this.status = TransferStatus.DISPATCHED;
    }

    void receive(String by, Instant at) { this.receivedBy = by; this.receivedAt = at; this.status = TransferStatus.RECEIVED; }
    void cancel() { this.status = TransferStatus.CANCELLED; }

    String getDocNo() { return docNo; }
    long getCompanyId() { return companyId; }
    TransferKind getKind() { return kind; }
    TransferStatus getStatus() { return status; }
    long getFromLocationId() { return fromLocationId; }
    long getToLocationId() { return toLocationId; }
    Long getTransitLocationId() { return transitLocationId; }
    Long getRequisitionId() { return requisitionId; }
    String getNote() { return note; }
    String getDispatchedBy() { return dispatchedBy; }
    Instant getDispatchedAt() { return dispatchedAt; }
    String getReceivedBy() { return receivedBy; }
    Instant getReceivedAt() { return receivedAt; }
    List<StockTransferLine> getLines() { return lines; }
}