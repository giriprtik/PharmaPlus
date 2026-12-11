package np.pharmaplus.sales.internal;

import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.sales.api.SaleDtos.InvoiceView;
import np.pharmaplus.sales.api.SaleDtos.PrintView;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/** Every print is recorded; the first is the original, later ones are copies (ADR-023 S9). */
@Service
@Transactional
class InvoicePrintService {

    private final SaleService sales;
    private final JdbcTemplate jdbc;
    private final AuditLog audit;

    InvoicePrintService(SaleService sales, JdbcTemplate jdbc, AuditLog audit) {
        this.sales = sales;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public PrintView print(long locationId, long invoiceId) {
        InvoiceView invoice = sales.get(locationId, invoiceId);           // 404 unless it was issued here
        // UPDLOCK+HOLDLOCK: two simultaneous prints get 1 and 2, never 1 and 1
        Integer copyNo = jdbc.queryForObject("""
                SELECT COALESCE(MAX(copy_no), 0) + 1 FROM dbo.sales_invoice_print WITH (UPDLOCK, HOLDLOCK)
                WHERE sales_invoice_id = ?""", Integer.class, invoiceId);
        String by = username();
        jdbc.update("""
                    INSERT INTO dbo.sales_invoice_print (sales_invoice_id, copy_no, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, SYSUTCDATETIME(), ?, SYSUTCDATETIME(), ?)""", invoiceId, copyNo, by, by);
        audit.record(AuditEvent.of(AuditAction.SALES_INVOICE_PRINTED).entity("SalesInvoice", invoiceId)
                .after(Map.of("docNo", invoice.docNo(), "copyNo", copyNo)));
        return new PrintView(copyNo, copyNo == 1, by, invoice);
    }

    private static String username() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p) return p.getUsername();
        throw new IllegalStateException("Printing needs a signed-in user");
    }
}