package np.pharmaplus.inventory.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;

import java.math.BigDecimal;

@Entity
@Table(name = "stock_requisition_line")
class StockRequisitionLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_requisition_id", nullable = false, updatable = false)
    private StockRequisition requisition;

    private int lineNo;
    private long productId;
    private long packUnitId;
    @Column(precision = 19, scale = 4) private BigDecimal qty;
    @Column(precision = 19, scale = 4) private BigDecimal baseQty;

    protected StockRequisitionLine() {}

    StockRequisitionLine(StockRequisition requisition, int lineNo, long productId, long packUnitId, BigDecimal qty, BigDecimal baseQty) {
        this.requisition = requisition;
        this.lineNo = lineNo;
        this.productId = productId;
        this.packUnitId = packUnitId;
        this.qty = qty;
        this.baseQty = baseQty;
    }
}