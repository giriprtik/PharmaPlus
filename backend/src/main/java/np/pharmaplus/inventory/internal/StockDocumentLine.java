package np.pharmaplus.inventory.internal;

import jakarta.persistence.*;
import np.pharmaplus.inventory.api.AdjustmentReason;
import np.pharmaplus.inventory.api.Direction;
import np.pharmaplus.inventory.internal.StockDocumentRules.LineInput;
import np.pharmaplus.shared.domain.BaseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "stock_document_line")
class StockDocumentLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false, updatable = false)
    private StockDocument document;

    private int lineNo;
    private long productId;
    private Long batchId;
    private String batchNo;
    private LocalDate mfgDate;
    private LocalDate expiryDate;

    @Enumerated(EnumType.STRING)
    private Direction direction;

    @Column(precision = 19, scale = 4)
    private BigDecimal qty;

    @Enumerated(EnumType.STRING)
    private AdjustmentReason reason;

    private String note;

    protected StockDocumentLine() {}

    StockDocumentLine(StockDocument document, int lineNo, LineInput in) {
        this.document = document;
        this.lineNo = lineNo;
        this.productId = in.productId();
        this.batchId = in.batchId();
        this.batchNo = BatchRules.normalizeBatchNo(in.batchNo());
        this.mfgDate = in.mfgDate();
        this.expiryDate = in.expiryDate();
        this.direction = in.direction();
        this.qty = in.qty();
        this.reason = in.reason();
        this.note = in.note() == null || in.note().isBlank() ? null : in.note().strip();
    }

    LineInput toInput() {
        return new LineInput(productId, batchId, batchNo, mfgDate, expiryDate, direction, qty, reason, note);
    }

    int getLineNo() { return lineNo; }
    long getProductId() { return productId; }
    Long getBatchId() { return batchId; }
    String getBatchNo() { return batchNo; }
    LocalDate getMfgDate() { return mfgDate; }
    LocalDate getExpiryDate() { return expiryDate; }
    Direction getDirection() { return direction; }
    BigDecimal getQty() { return qty; }
    AdjustmentReason getReason() { return reason; }
    String getNote() { return note; }
}