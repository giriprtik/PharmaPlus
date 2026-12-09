package np.pharmaplus.inventory.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.shared.domain.BaseEntity;
import np.pharmaplus.shared.domain.Qty;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;

/**
 * S2: one movement, never changed. @Immutable: Hibernate never issues an UPDATE for it (the database DENY is the backstop).
 * Direction comes from the type; exactly one of qty_in / qty_out is positive (ck_stock_ledger_direction).
 */
@Entity
@Immutable
@Table(name = "stock_ledger")
class StockLedgerEntry extends BaseEntity {

    @Column(name = "location_id", nullable = false) private Long locationId;
    @Column(name = "batch_id", nullable = false) private Long batchId;
    @Column(name = "product_id", nullable = false) private Long productId;

    @Enumerated(EnumType.STRING) @Column(name = "movement_type", nullable = false, length = 20)
    private MovementType type;

    @Column(name = "qty_in", nullable = false, precision = 19, scale = 4) private BigDecimal qtyIn;
    @Column(name = "qty_out", nullable = false, precision = 19, scale = 4) private BigDecimal qtyOut;
    @Column(name = "balance_after", nullable = false, precision = 19, scale = 4) private BigDecimal balanceAfter;

    @Column(name = "doc_type", nullable = false, length = 30) private String docType;
    @Column(name = "doc_id") private Long docId;
    @Column(name = "doc_line_id") private Long docLineId;
    @Nationalized @Column(name = "reason", length = 200) private String reason;

    @Column(name = "unit_cost", precision = 19, scale = 4) private BigDecimal unitCost;

    protected StockLedgerEntry() {}

    StockLedgerEntry(StockBalance balance, MovementType type, Qty qty, Qty balanceAfter,
                     String docType, Long docId, Long docLineId, String reason, BigDecimal unitCost) {
        if (!qty.isPositive()) throw new IllegalArgumentException("A movement needs a positive quantity");
        this.locationId = balance.getLocationId();
        this.batchId = balance.getBatchId();
        this.productId = balance.getProductId();
        this.type = type;
        this.qtyIn = type.isInbound() ? qty.value() : BigDecimal.ZERO;
        this.qtyOut = type.isInbound() ? BigDecimal.ZERO : qty.value();
        this.balanceAfter = balanceAfter.value();
        this.docType = docType;
        this.docId = docId;
        this.docLineId = docLineId;
        this.reason = reason;
        this.unitCost = unitCost;
    }

    Long getLocationId() { return locationId; }
    Long getBatchId() { return batchId; }
    Long getProductId() { return productId; }
    MovementType getType() { return type; }
    Qty getQtyIn() { return new Qty(qtyIn); }
    Qty getQtyOut() { return new Qty(qtyOut); }
    Qty getBalanceAfter() { return new Qty(balanceAfter); }
    String getDocType() { return docType; }
    Long getDocId() { return docId; }
    Long getDocLineId() { return docLineId; }
    String getReason() { return reason; }
    BigDecimal getUnitCost() { return unitCost; }
}