package np.pharmaplus.sales.internal;

import np.pharmaplus.sales.api.ReturnDtos.CreditNotePrintView;
import np.pharmaplus.sales.api.ReturnDtos.ReturnView;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.text.AmountInWords;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static np.pharmaplus.sales.internal.SaleService.currentUser;

/** ADR-024 R5: every credit-note print is recorded; the first is the original. Same rules as invoice prints (S11). */
@Service
@Transactional
class ReturnPrintService {

    private final SalesReturnService returns;
    private final SaleService sales;
    private final JdbcTemplate jdbc;
    private final AuditLog audit;

    ReturnPrintService(SalesReturnService returns, SaleService sales, JdbcTemplate jdbc, AuditLog audit) {
        this.returns = returns;
        this.sales = sales;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public CreditNotePrintView print(long locationId, long returnId) {
        ReturnView cn = returns.get(locationId, returnId);                 // 404 unless issued here
        Integer copyNo = jdbc.queryForObject("""
                SELECT COALESCE(MAX(copy_no), 0) + 1 FROM dbo.sales_return_print WITH (UPDLOCK, HOLDLOCK)
                WHERE sales_return_id = ?""", Integer.class, returnId);
        String by = currentUser().getUsername();
        jdbc.update("""
                INSERT INTO dbo.sales_return_print (sales_return_id, copy_no, created_at, created_by)
                VALUES (?, ?, SYSUTCDATETIME(), ?)""", returnId, copyNo, by);
        audit.record(AuditEvent.of(AuditAction.SALES_RETURN_PRINTED).entity("SalesReturn", returnId)
                .after(Map.of("docNo", cn.docNo(), "copyNo", copyNo)));
        return new CreditNotePrintView(copyNo, copyNo == 1, by, cn, sales.bs(cn.returnDate()),
                AmountInWords.rupees(cn.totals().total()), sales.seller(locationId));
    }
}