package np.pharmaplus.inventory.internal;

import jakarta.persistence.*;
import np.pharmaplus.inventory.api.StockDocumentStatus;
import np.pharmaplus.inventory.api.StockDocumentType;
import np.pharmaplus.inventory.internal.StockDocumentRules.LineInput;
import np.pharmaplus.shared.domain.BaseEntity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** ADR-021 S14. Status changes only through the methods below; the service checks StockDocumentRules.canMove first. */
@Entity
@Table(name = "stock_document")
class StockDocument extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type", nullable = false, updatable = false)
    private StockDocumentType type;

    private String docNo;

    @Column(nullable = false, updatable = false)
    private long companyId;

    @Column(nullable = false, updatable = false)
    private long locationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StockDocumentStatus status;

    private String note;
    private Instant submittedAt;
    private String submittedBy;
    private Instant decidedAt;
    private String decidedBy;
    private String rejectReason;

    @OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo")
    private List<StockDocumentLine> lines = new ArrayList<>();

    protected StockDocument() {}

    StockDocument(StockDocumentType type, long companyId, long locationId, String note) {
        this.type = type;
        this.companyId = companyId;
        this.locationId = locationId;
        this.note = note;
        this.status = StockDocumentStatus.DRAFT;
    }

    void addLine(int lineNo, LineInput input) {
        lines.add(new StockDocumentLine(this, lineNo, input));
    }

    void setNote(String note) { this.note = note; }

    void submit(String docNo, String by, Instant at) {
        this.docNo = docNo;
        this.submittedBy = by;
        this.submittedAt = at;
        this.status = StockDocumentStatus.SUBMITTED;
    }

    void post(String docNo, String by, Instant at) {
        this.docNo = docNo;
        decide(StockDocumentStatus.POSTED, by, at);
    }

    void reject(String by, Instant at, String reason) {
        this.rejectReason = reason;
        decide(StockDocumentStatus.REJECTED, by, at);
    }

    void cancel(String by, Instant at) {
        decide(StockDocumentStatus.CANCELLED, by, at);
    }

    private void decide(StockDocumentStatus to, String by, Instant at) {
        this.status = to;
        this.decidedBy = by;
        this.decidedAt = at;
    }

    StockDocumentType getType() { return type; }
    String getDocNo() { return docNo; }
    long getCompanyId() { return companyId; }
    long getLocationId() { return locationId; }
    StockDocumentStatus getStatus() { return status; }
    String getNote() { return note; }
    Instant getSubmittedAt() { return submittedAt; }
    String getSubmittedBy() { return submittedBy; }
    Instant getDecidedAt() { return decidedAt; }
    String getDecidedBy() { return decidedBy; }
    String getRejectReason() { return rejectReason; }
    List<StockDocumentLine> getLines() { return lines; }
}