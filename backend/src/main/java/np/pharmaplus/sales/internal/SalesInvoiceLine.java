package np.pharmaplus.sales.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Immutable
@Table(name = "sales_invoice_line")
class SalesInvoiceLine extends BaseEntity {

    record Data(int cartLine, long productId, long packUnitId, String packName, BigDecimal packSize, long batchId,
                String batchNo, LocalDate expiryDate, BigDecimal qty, BigDecimal discountPercent, boolean vatable,
                boolean prescriptionRequired, SaleMath.LineAmounts amounts) {}

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sales_invoice_id", nullable = false, updatable = false)
    private SalesInvoice invoice;

    private int lineNo;
    private long productId;
    private long packUnitId;
    @Nationalized private String packName;
    @Column(precision = 19, scale = 4) private BigDecimal packSize;
    private long batchId;
    private String batchNo;
    private LocalDate expiryDate;
    @Column(precision = 19, scale = 4) private BigDecimal qty;
    @Column(precision = 19, scale = 4) private BigDecimal baseQty;
    @Column(precision = 19, scale = 4) private BigDecimal unitPrice;
    @Column(precision = 19, scale = 4) private BigDecimal grossAmount;
    @Column(precision = 19, scale = 4) private BigDecimal discountPercent;
    @Column(precision = 19, scale = 4) private BigDecimal discountAmount;
    private boolean vatable;
    @Column(precision = 19, scale = 4) private BigDecimal taxableAmount;
    @Column(precision = 19, scale = 4) private BigDecimal vatAmount;
    @Column(precision = 19, scale = 4) private BigDecimal netAmount;
    @Column(precision = 19, scale = 4) private BigDecimal unitCost;
    @Column(precision = 19, scale = 4) private BigDecimal costAmount;
    private boolean prescriptionRequired;
    @Transient private int cartLine;          // view only (not stored)

    protected SalesInvoiceLine() {}

    SalesInvoiceLine(SalesInvoice invoice, int lineNo, Data d) {
        this.invoice = invoice;
        this.lineNo = lineNo;
        this.cartLine = d.cartLine();
        this.productId = d.productId();
        this.packUnitId = d.packUnitId();
        this.packName = d.packName();
        this.packSize = d.packSize();
        this.batchId = d.batchId();
        this.batchNo = d.batchNo();
        this.expiryDate = d.expiryDate();
        this.qty = d.qty();
        this.baseQty = d.amounts().baseQty();
        this.unitPrice = d.amounts().unitPrice();
        this.grossAmount = d.amounts().gross();
        this.discountPercent = d.discountPercent();
        this.discountAmount = d.amounts().discount();
        this.vatable = d.vatable();
        this.taxableAmount = d.amounts().taxable();
        this.vatAmount = d.amounts().vat();
        this.netAmount = d.amounts().net();
        this.unitCost = d.amounts().unitCost();
        this.costAmount = d.amounts().cost();
        this.prescriptionRequired = d.prescriptionRequired();
    }

    int getLineNo() { return lineNo; }
    int getCartLine() { return cartLine; }
    long getProductId() { return productId; }
    long getPackUnitId() { return packUnitId; }
    String getPackName() { return packName; }
    BigDecimal getPackSize() { return packSize; }
    long getBatchId() { return batchId; }
    String getBatchNo() { return batchNo; }
    LocalDate getExpiryDate() { return expiryDate; }
    BigDecimal getQty() { return qty; }
    BigDecimal getBaseQty() { return baseQty; }
    BigDecimal getUnitPrice() { return unitPrice; }
    BigDecimal getGrossAmount() { return grossAmount; }
    BigDecimal getDiscountPercent() { return discountPercent; }
    BigDecimal getDiscountAmount() { return discountAmount; }
    boolean isVatable() { return vatable; }
    BigDecimal getVatAmount() { return vatAmount; }
    BigDecimal getNetAmount() { return netAmount; }
    boolean isPrescriptionRequired() { return prescriptionRequired; }
}