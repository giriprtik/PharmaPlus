package np.pharmaplus.sales.internal;

import np.pharmaplus.sales.api.SaleDtos.DayListView;
import np.pharmaplus.sales.api.SaleDtos.InvoiceSummary;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The day list (ADR-023): one location, one invoice date, optional search on doc no / customer / PAN. Read only. */
@Service
@Transactional(readOnly = true)
class SalesInvoiceQuery {

    static final int MAX_PAGE_SIZE = 100;

    private static final String WHERE = """
            FROM dbo.sales_invoice i
            WHERE i.location_id = :loc AND i.invoice_date = :date
              AND (:q IS NULL OR i.doc_no LIKE :q ESCAPE '!' OR i.customer_name LIKE :q ESCAPE '!'
                   OR i.customer_pan LIKE :q ESCAPE '!')
            """;

    private final NamedParameterJdbcTemplate jdbc;

    SalesInvoiceQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    DayListView day(long locationId, LocalDate date, String q, int page, int size) {
        int p = Math.max(page, 0);
        int s = Math.clamp(size, 1, MAX_PAGE_SIZE);
        var params = new MapSqlParameterSource()
                .addValue("loc", locationId)
                .addValue("date", date)
                .addValue("q", like(q))
                .addValue("off", (long) p * s)
                .addValue("size", s);

        var sums = jdbc.queryForMap("SELECT COUNT(*) AS n, COALESCE(SUM(i.total_amount), 0) AS amount " + WHERE, params);
        long total = ((Number) sums.get("n")).longValue();
        BigDecimal dayTotal = (BigDecimal) sums.get("amount");

        List<InvoiceSummary> items = jdbc.query("""
                SELECT i.id, i.doc_no, i.created_at, i.created_by, i.customer_name, i.total_amount,
                       (SELECT STRING_AGG(pm.method, ',') WITHIN GROUP (ORDER BY pm.line_no)
                        FROM dbo.sales_payment pm WHERE pm.sales_invoice_id = i.id) AS methods
                """ + WHERE + """
                ORDER BY i.id DESC
                OFFSET :off ROWS FETCH NEXT :size ROWS ONLY""", params, (rs, i) -> {
            String methods = rs.getString("methods");
            return new InvoiceSummary(rs.getLong("id"), rs.getString("doc_no"),
                    rs.getObject("created_at", LocalDateTime.class).toInstant(ZoneOffset.UTC),     // stored as UTC
                    rs.getString("created_by"), rs.getString("customer_name"), rs.getBigDecimal("total_amount"),
                    methods == null ? List.of() : Arrays.asList(methods.split(",")));
        });
        return new DayListView(date, items, p, s, total, dayTotal);
    }

    /** Contains-search; '!' is the LIKE escape (standards: SQL Server traps). */
    private static String like(String q) {
        if (q == null || q.isBlank()) return null;
        String t = q.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_").replace("[", "![");
        return "%" + t + "%";
    }
}