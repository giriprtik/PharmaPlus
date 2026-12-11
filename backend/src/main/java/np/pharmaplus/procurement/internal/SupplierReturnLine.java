package np.pharmaplus.procurement.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;

import java.math.BigDecimal;

@Entity
@Table(name = "supplier_return_line")
class SupplierReturnLine extends BaseEntity {

    record Data(long goodsReceiptLineId, long batchId, long fromLocationId, BigDecimal qty, BigDecimal baseQty,
                BigDecimal unitCost, BigDecimal amount) {}

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_return_id", nullable = false, updatable = false)
    private SupplierReturn supplierReturn;

    private int lineNo;
    private long goodsReceiptLineId;
    private long batchId;
    private long fromLocationId;
    @Column(precision = 19, scale = 4) private BigDecimal qty;
    @Column(precision = 19, scale = 4) private BigDecimal baseQty;
    @Column(precision = 19, scale = 4) private BigDecimal unitCost;
    @Column(precision = 19, scale = 4) private BigDecimal amount;

    protected SupplierReturnLine() {}

    SupplierReturnLine(SupplierReturn supplierReturn, int lineNo, Data d) {
        this.supplierReturn = supplierReturn;
        this.lineNo = lineNo;
        this.goodsReceiptLineId = d.goodsReceiptLineId();
        this.batchId = d.batchId();
        this.fromLocationId = d.fromLocationId();
        this.qty = d.qty();
        this.baseQty = d.baseQty();
        this.unitCost = d.unitCost();
        this.amount = d.amount();
    }

    int getLineNo() { return lineNo; }
    long getGoodsReceiptLineId() { return goodsReceiptLineId; }
    long getBatchId() { return batchId; }
    long getFromLocationId() { return fromLocationId; }
    BigDecimal getQty() { return qty; }
    BigDecimal getBaseQty() { return baseQty; }
    BigDecimal getUnitCost() { return unitCost; }
    BigDecimal getAmount() { return amount; }
}