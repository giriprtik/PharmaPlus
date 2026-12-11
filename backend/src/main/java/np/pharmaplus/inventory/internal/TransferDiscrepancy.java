package np.pharmaplus.inventory.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.time.Instant;

/** ADR-025 T4. Rows are inserted by StockTransferService.receive; this entity only moves them along. */
@Entity
@Table(name = "transfer_discrepancy")
class TransferDiscrepancy extends BaseEntity {

    private long stockTransferLineId;
    private String kind;
    @Column(precision = 19, scale = 4) private BigDecimal qty;
    private String status;
    private String proposedResolution;
    @Nationalized private String proposedBy;
    private Instant proposedAt;
    @Nationalized private String confirmedBy;
    private Instant confirmedAt;
    @Nationalized private String note;

    protected TransferDiscrepancy() {}

    void propose(String resolution, String by, Instant at, String note) {
        this.proposedResolution = resolution;
        this.proposedBy = by;
        this.proposedAt = at;
        this.note = note;
        this.status = "PROPOSED";
    }

    void confirm(String by, Instant at) {
        this.confirmedBy = by;
        this.confirmedAt = at;
        this.status = "RESOLVED";
    }

    long getStockTransferLineId() { return stockTransferLineId; }
    String getKind() { return kind; }
    BigDecimal getQty() { return qty; }
    String getStatus() { return status; }
    String getProposedResolution() { return proposedResolution; }
    String getProposedBy() { return proposedBy; }
}