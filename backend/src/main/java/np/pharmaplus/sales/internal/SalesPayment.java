package np.pharmaplus.sales.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;

@Entity
@Immutable
@Table(name = "sales_payment")
class SalesPayment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sales_invoice_id", nullable = false, updatable = false)
    private SalesInvoice invoice;

    private int lineNo;
    private String method;
    @Column(precision = 19, scale = 4) private BigDecimal amount;
    @Nationalized private String reference;

    protected SalesPayment() {}

    SalesPayment(SalesInvoice invoice, int lineNo, String method, BigDecimal amount, String reference) {
        this.invoice = invoice;
        this.lineNo = lineNo;
        this.method = method;
        this.amount = amount;
        this.reference = reference;
    }

    String getMethod() { return method; }
    BigDecimal getAmount() { return amount; }
    String getReference() { return reference; }
}