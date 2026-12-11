package np.pharmaplus.sales.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;

@Entity
@Immutable
@Table(name = "sales_return_line")
class SalesReturnLine extends BaseEntity {

    record Data(int requestLine, long salesInvoiceLineId, long productId, long batchId, BigDecimal qty, String destination, long toLocationId,
                BigDecimal unitCost, ReturnMath.Share share) {}

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sales_return_id", nullable = false, updatable = false)
    private SalesReturn salesReturn;

    private int lineNo;
    private long salesInvoiceLineId;
    private long productId;
    private long batchId;
    @Column(precision = 19, scale = 4) private BigDecimal qty;
    @Column(precision = 19, scale = 4) private BigDecimal baseQty;
    @Column(precision = 19, scale = 4) private BigDecimal grossAmount;
    @Column(precision = 19, scale = 4) private BigDecimal discountAmount;
    @Column(precision = 19, scale = 4) private BigDecimal taxableAmount;
    @Column(precision = 19, scale = 4) private BigDecimal vatAmount;
    @Column(precision = 19, scale = 4) private BigDecimal netAmount;
    @Column(precision = 19, scale = 4) private BigDecimal unitCost;
    private String destination;
    private long toLocationId;

    protected SalesReturnLine() {}

    SalesReturnLine(SalesReturn salesReturn, int lineNo, Data d) {
        this.salesReturn = salesReturn;
        this.lineNo = lineNo;
        this.salesInvoiceLineId = d.salesInvoiceLineId();
        this.productId = d.productId();
        this.batchId = d.batchId();
        this.qty = d.qty();
        this.baseQty = d.share().baseQty();
        this.grossAmount = d.share().gross();
        this.discountAmount = d.share().discount();
        this.taxableAmount = d.share().taxable();
        this.vatAmount = d.share().vat();
        this.netAmount = d.share().net();
        this.unitCost = d.unitCost();
        this.destination = d.destination();
        this.toLocationId = d.toLocationId();
    }

    int getLineNo() { return lineNo; }
    long getSalesInvoiceLineId() { return salesInvoiceLineId; }
    long getProductId() { return productId; }
    long getBatchId() { return batchId; }
    BigDecimal getQty() { return qty; }
    BigDecimal getBaseQty() { return baseQty; }
    BigDecimal getGrossAmount() { return grossAmount; }
    BigDecimal getDiscountAmount() { return discountAmount; }
    BigDecimal getVatAmount() { return vatAmount; }
    BigDecimal getNetAmount() { return netAmount; }
    String getDestination() { return destination; }
    long getToLocationId() { return toLocationId; }
}