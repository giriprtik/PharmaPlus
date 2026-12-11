package np.pharmaplus.sales.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** ADR-024 R5: a credit note, written once. */
@Entity
@Immutable
@Table(name = "sales_return")
class SalesReturn extends BaseEntity {

    record Header(String docNo, long companyId, long branchId, long locationId, long salesInvoiceId, String clientRef,
                  LocalDate returnDate, String reason, BigDecimal gross, BigDecimal discount, BigDecimal taxable,
                  BigDecimal exempt, BigDecimal vat, BigDecimal total, BigDecimal cost, String overridesUsed) {}

    @Nationalized private String docNo;
    private long companyId;
    private long branchId;
    private long locationId;
    private long salesInvoiceId;
    private String clientRef;
    private LocalDate returnDate;
    @Nationalized private String reason;
    @Column(precision = 19, scale = 4) private BigDecimal grossAmount;
    @Column(precision = 19, scale = 4) private BigDecimal discountAmount;
    @Column(precision = 19, scale = 4) private BigDecimal taxableAmount;
    @Column(precision = 19, scale = 4) private BigDecimal exemptAmount;
    @Column(precision = 19, scale = 4) private BigDecimal vatAmount;
    @Column(precision = 19, scale = 4) private BigDecimal totalAmount;
    @Column(precision = 19, scale = 4) private BigDecimal costAmount;
    @Nationalized private String overridesUsed;

    @OneToMany(mappedBy = "salesReturn", cascade = CascadeType.PERSIST)
    @OrderBy("lineNo")
    private List<SalesReturnLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "salesReturn", cascade = CascadeType.PERSIST)
    @OrderBy("lineNo")
    private List<SalesRefund> refunds = new ArrayList<>();

    protected SalesReturn() {}

    SalesReturn(Header h) {
        this.docNo = h.docNo();
        this.companyId = h.companyId();
        this.branchId = h.branchId();
        this.locationId = h.locationId();
        this.salesInvoiceId = h.salesInvoiceId();
        this.clientRef = h.clientRef();
        this.returnDate = h.returnDate();
        this.reason = h.reason();
        this.grossAmount = h.gross();
        this.discountAmount = h.discount();
        this.taxableAmount = h.taxable();
        this.exemptAmount = h.exempt();
        this.vatAmount = h.vat();
        this.totalAmount = h.total();
        this.costAmount = h.cost();
        this.overridesUsed = h.overridesUsed();
    }

    SalesReturnLine addLine(SalesReturnLine.Data d) {
        SalesReturnLine line = new SalesReturnLine(this, lines.size() + 1, d);
        lines.add(line);
        return line;
    }

    void addRefund(String method, BigDecimal amount, String reference) {
        refunds.add(new SalesRefund(this, refunds.size() + 1, method, amount, reference));
    }

    String getDocNo() { return docNo; }
    long getLocationId() { return locationId; }
    long getSalesInvoiceId() { return salesInvoiceId; }
    LocalDate getReturnDate() { return returnDate; }
    String getReason() { return reason; }
    BigDecimal getGrossAmount() { return grossAmount; }
    BigDecimal getDiscountAmount() { return discountAmount; }
    BigDecimal getTaxableAmount() { return taxableAmount; }
    BigDecimal getExemptAmount() { return exemptAmount; }
    BigDecimal getVatAmount() { return vatAmount; }
    BigDecimal getTotalAmount() { return totalAmount; }
    String getOverridesUsed() { return overridesUsed; }
    List<SalesReturnLine> getLines() { return lines; }
    List<SalesRefund> getRefunds() { return refunds; }
}