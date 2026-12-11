package np.pharmaplus.sales.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** ADR-023 S9: written once, never updated (@Immutable here, DENY UPDATE in the database). */
@Entity
@Immutable
@Table(name = "sales_invoice")
class SalesInvoice extends BaseEntity {

    record Header(String docNo, long companyId, long branchId, long locationId, String clientRef, LocalDate invoiceDate,
                  String customerName, String customerPan, String prescriberName, String prescriberNmcNo,
                  String patientName, BigDecimal vatRate, SaleMath.Totals totals, BigDecimal paid, BigDecimal change,
                  String overridesUsed) {}

    @Nationalized private String docNo;
    private long companyId;
    private long branchId;
    private long locationId;
    private String clientRef;
    private LocalDate invoiceDate;
    @Nationalized private String customerName;
    private String customerPan;
    @Nationalized private String prescriberName;
    private String prescriberNmcNo;
    @Nationalized private String patientName;
    @Column(precision = 19, scale = 4) private BigDecimal vatRate;
    @Column(precision = 19, scale = 4) private BigDecimal grossAmount;
    @Column(precision = 19, scale = 4) private BigDecimal discountAmount;
    @Column(precision = 19, scale = 4) private BigDecimal taxableAmount;
    @Column(precision = 19, scale = 4) private BigDecimal exemptAmount;
    @Column(precision = 19, scale = 4) private BigDecimal vatAmount;
    @Column(precision = 19, scale = 4) private BigDecimal totalAmount;
    @Column(precision = 19, scale = 4) private BigDecimal paidAmount;
    @Column(precision = 19, scale = 4) private BigDecimal changeAmount;
    @Column(precision = 19, scale = 4) private BigDecimal costAmount;
    @Nationalized private String overridesUsed;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.PERSIST)
    @OrderBy("lineNo")
    private List<SalesInvoiceLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.PERSIST)
    @OrderBy("lineNo")
    private List<SalesPayment> payments = new ArrayList<>();

    protected SalesInvoice() {}

    SalesInvoice(Header h) {
        this.docNo = h.docNo();
        this.companyId = h.companyId();
        this.branchId = h.branchId();
        this.locationId = h.locationId();
        this.clientRef = h.clientRef();
        this.invoiceDate = h.invoiceDate();
        this.customerName = h.customerName();
        this.customerPan = h.customerPan();
        this.prescriberName = h.prescriberName();
        this.prescriberNmcNo = h.prescriberNmcNo();
        this.patientName = h.patientName();
        this.vatRate = h.vatRate();
        this.grossAmount = h.totals().gross();
        this.discountAmount = h.totals().discount();
        this.taxableAmount = h.totals().taxable();
        this.exemptAmount = h.totals().exempt();
        this.vatAmount = h.totals().vat();
        this.totalAmount = h.totals().total();
        this.paidAmount = h.paid();
        this.changeAmount = h.change();
        this.costAmount = h.totals().cost();
        this.overridesUsed = h.overridesUsed();
    }

    SalesInvoiceLine addLine(SalesInvoiceLine.Data d) {
        SalesInvoiceLine line = new SalesInvoiceLine(this, lines.size() + 1, d);
        lines.add(line);
        return line;
    }

    void addPayment(String method, BigDecimal amount, String reference) {
        payments.add(new SalesPayment(this, payments.size() + 1, method, amount, reference));
    }

    String getDocNo() { return docNo; }
    long getLocationId() { return locationId; }
    String getClientRef() { return clientRef; }
    LocalDate getInvoiceDate() { return invoiceDate; }
    String getCustomerName() { return customerName; }
    String getCustomerPan() { return customerPan; }
    String getPrescriberName() { return prescriberName; }
    String getPrescriberNmcNo() { return prescriberNmcNo; }
    String getPatientName() { return patientName; }
    BigDecimal getVatRate() { return vatRate; }
    BigDecimal getGrossAmount() { return grossAmount; }
    BigDecimal getDiscountAmount() { return discountAmount; }
    BigDecimal getTaxableAmount() { return taxableAmount; }
    BigDecimal getExemptAmount() { return exemptAmount; }
    BigDecimal getVatAmount() { return vatAmount; }
    BigDecimal getTotalAmount() { return totalAmount; }
    BigDecimal getPaidAmount() { return paidAmount; }
    BigDecimal getChangeAmount() { return changeAmount; }
    String getOverridesUsed() { return overridesUsed; }
    List<SalesInvoiceLine> getLines() { return lines; }
    List<SalesPayment> getPayments() { return payments; }
}