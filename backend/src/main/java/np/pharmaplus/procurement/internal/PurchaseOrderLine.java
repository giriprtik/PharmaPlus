package np.pharmaplus.procurement.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;

@Entity
@Table(name = "purchase_order_line")
class PurchaseOrderLine extends BaseEntity {

    /** Validated line content, pack details already looked up (snapshots). */
    record Data(long productId, long packUnitId, String packName, BigDecimal packSize, boolean vatable, BigDecimal qty,
                BigDecimal freeQty, BigDecimal rate, BigDecimal discountPercent) {}

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false, updatable = false)
    private PurchaseOrder order;

    private int lineNo;
    private long productId;
    private long packUnitId;

    @Nationalized
    private String packName;

    @Column(precision = 19, scale = 4)
    private BigDecimal packSize;

    private boolean vatable;

    @Column(precision = 19, scale = 4)
    private BigDecimal qty;

    @Column(precision = 19, scale = 4)
    private BigDecimal freeQty;

    @Column(precision = 19, scale = 4)
    private BigDecimal rate;

    @Column(precision = 19, scale = 4)
    private BigDecimal discountPercent;

    @Column(precision = 19, scale = 4)
    private BigDecimal receivedQty = BigDecimal.ZERO;

    protected PurchaseOrderLine() {}

    PurchaseOrderLine(PurchaseOrder order, int lineNo, Data d) {
        this.order = order;
        this.lineNo = lineNo;
        this.productId = d.productId();
        this.packUnitId = d.packUnitId();
        this.packName = d.packName();
        this.packSize = d.packSize();
        this.vatable = d.vatable();
        this.qty = d.qty();
        this.freeQty = d.freeQty();
        this.rate = d.rate();
        this.discountPercent = d.discountPercent();
    }

    PurchaseLineMath.LineInput mathInput(BigDecimal vatRatePercent) {
        return new PurchaseLineMath.LineInput(qty, freeQty, packSize, rate, discountPercent, vatable, vatRatePercent);
    }

    /** Packs (paid + free) received by a posted goods receipt. */
    void addReceived(BigDecimal packs) { receivedQty = receivedQty.add(packs); }
    BigDecimal ordered() { return qty.add(freeQty); }

    int getLineNo() { return lineNo; }
    long getProductId() { return productId; }
    long getPackUnitId() { return packUnitId; }
    String getPackName() { return packName; }
    BigDecimal getPackSize() { return packSize; }
    boolean isVatable() { return vatable; }
    BigDecimal getQty() { return qty; }
    BigDecimal getFreeQty() { return freeQty; }
    BigDecimal getRate() { return rate; }
    BigDecimal getDiscountPercent() { return discountPercent; }
    BigDecimal getReceivedQty() { return receivedQty; }
}