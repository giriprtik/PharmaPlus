package np.pharmaplus.procurement.internal;

import jakarta.persistence.*;
import np.pharmaplus.procurement.internal.PurchaseLineMath.LineAmounts;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "goods_receipt_line")
class GoodsReceiptLine extends BaseEntity {

    record Data(Long purchaseOrderLineId, long productId, long packUnitId, String packName, BigDecimal packSize,
                boolean vatable, String batchNo, LocalDate mfgDate, LocalDate expiryDate, BigDecimal mrp,
                BigDecimal qty, BigDecimal freeQty, BigDecimal rate, BigDecimal discountPercent) {}

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "goods_receipt_id", nullable = false, updatable = false)
    private GoodsReceipt receipt;

    private int lineNo;
    private Long purchaseOrderLineId;
    private long productId;
    private long packUnitId;
    @Nationalized private String packName;
    @Column(precision = 19, scale = 4) private BigDecimal packSize;
    private boolean vatable;
    private String batchNo;
    private LocalDate mfgDate;
    private LocalDate expiryDate;
    @Column(precision = 19, scale = 4) private BigDecimal mrp;
    @Column(precision = 19, scale = 4) private BigDecimal qty;
    @Column(precision = 19, scale = 4) private BigDecimal freeQty;
    @Column(precision = 19, scale = 4) private BigDecimal rate;
    @Column(precision = 19, scale = 4) private BigDecimal discountPercent;
    @Column(precision = 19, scale = 4) private BigDecimal receivedBaseQty;
    @Column(precision = 19, scale = 4) private BigDecimal unitCost;
    @Column(precision = 19, scale = 4) private BigDecimal grossAmount;
    @Column(precision = 19, scale = 4) private BigDecimal discountAmount;
    @Column(precision = 19, scale = 4) private BigDecimal netAmount;
    @Column(precision = 19, scale = 4) private BigDecimal vatAmount;
    @Column(precision = 19, scale = 4) private BigDecimal totalAmount;
    private Long batchId;

    protected GoodsReceiptLine() {}

    GoodsReceiptLine(GoodsReceipt receipt, int lineNo, Data d) {
        this.receipt = receipt;
        this.lineNo = lineNo;
        this.purchaseOrderLineId = d.purchaseOrderLineId();
        this.productId = d.productId();
        this.packUnitId = d.packUnitId();
        this.packName = d.packName();
        this.packSize = d.packSize();
        this.vatable = d.vatable();
        this.batchNo = d.batchNo();
        this.mfgDate = d.mfgDate();
        this.expiryDate = d.expiryDate();
        this.mrp = d.mrp();
        this.qty = d.qty();
        this.freeQty = d.freeQty();
        this.rate = d.rate();
        this.discountPercent = d.discountPercent();
    }

    PurchaseLineMath.LineInput mathInput(BigDecimal vatRatePercent) {
        return new PurchaseLineMath.LineInput(qty, freeQty, packSize, rate, discountPercent, vatable, vatRatePercent);
    }

    void posted(LineAmounts a, long batchId) {
        this.receivedBaseQty = a.receivedBaseQty().value();
        this.unitCost = a.unitCost();
        this.grossAmount = a.gross();
        this.discountAmount = a.discount();
        this.netAmount = a.net();
        this.vatAmount = a.vat();
        this.totalAmount = a.total();
        this.batchId = batchId;
    }

    int getLineNo() { return lineNo; }
    Long getPurchaseOrderLineId() { return purchaseOrderLineId; }
    long getProductId() { return productId; }
    long getPackUnitId() { return packUnitId; }
    String getPackName() { return packName; }
    BigDecimal getPackSize() { return packSize; }
    boolean isVatable() { return vatable; }
    String getBatchNo() { return batchNo; }
    LocalDate getMfgDate() { return mfgDate; }
    LocalDate getExpiryDate() { return expiryDate; }
    BigDecimal getMrp() { return mrp; }
    BigDecimal getQty() { return qty; }
    BigDecimal getFreeQty() { return freeQty; }
    BigDecimal getRate() { return rate; }
    BigDecimal getDiscountPercent() { return discountPercent; }
    BigDecimal getReceivedBaseQty() { return receivedBaseQty; }
    BigDecimal getUnitCost() { return unitCost; }
    BigDecimal getGrossAmount() { return grossAmount; }
    BigDecimal getDiscountAmount() { return discountAmount; }
    BigDecimal getNetAmount() { return netAmount; }
    BigDecimal getVatAmount() { return vatAmount; }
    BigDecimal getTotalAmount() { return totalAmount; }
    Long getBatchId() { return batchId; }
}