package np.pharmaplus.sales.internal;

import np.pharmaplus.identity.api.OverrideAction;
import np.pharmaplus.identity.api.OverrideApprovals;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.ReturnIn;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.sales.api.ReturnDtos.*;
import np.pharmaplus.sales.api.SaleDtos.Problem;
import np.pharmaplus.sales.api.SaleDtos.Shortage;
import np.pharmaplus.sales.api.SaleDtos.Totals;
import np.pharmaplus.sales.api.SalesErrors;
import np.pharmaplus.sales.internal.ReturnMath.Amounts;
import np.pharmaplus.sales.internal.ReturnMath.Refund;
import np.pharmaplus.sales.internal.ReturnMath.Share;
import np.pharmaplus.sales.internal.SaleMath.Method;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.numbering.DocType;
import np.pharmaplus.shared.numbering.DocumentNumbers;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.shared.settings.Settings;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

import static np.pharmaplus.sales.internal.SaleService.blank;
import static np.pharmaplus.sales.internal.SaleService.clean;
import static np.pharmaplus.sales.internal.SaleService.currentUser;
import static np.pharmaplus.sales.internal.SaleService.violations;

/** ADR-024 R1–R8: customer returns against an issued invoice. */
@Service
@Transactional
class SalesReturnService {

    static final String DOC_TYPE = "SALES_RETURN";
    static final String INVOICE_REQUIRED = "INVOICE_REQUIRED";
    static final String REASON_REQUIRED = "REASON_REQUIRED";
    static final String NO_LINES = "NO_LINES";
    static final String TOO_MANY_LINES = "TOO_MANY_LINES";
    static final String LINE_NOT_ON_INVOICE = "LINE_NOT_ON_INVOICE";
    static final String DUPLICATE_LINE = "DUPLICATE_LINE";
    static final String QTY_INVALID = "QTY_INVALID";
    static final String QTY_EXCEEDS_RETURNABLE = "QTY_EXCEEDS_RETURNABLE";
    static final String DESTINATION_INVALID = "DESTINATION_INVALID";
    static final String QUARANTINE_LOCATION_MISSING = "QUARANTINE_LOCATION_MISSING";
    static final String NOTHING_TO_REFUND = "NOTHING_TO_REFUND";

    private static final Pattern CLIENT_REF = Pattern.compile("[A-Za-z0-9-]{8,36}");

    enum Destination { RESTOCK, QUARANTINE }

    record Outcome(ReturnView view, boolean created) {}

    record Invoice(long id, String docNo, long companyId, long branchId, LocalDate invoiceDate, BigDecimal change) {}

    record SoldLine(long id, long productId, long batchId, LocalDate batchExpiry, BigDecimal packSize, boolean vatable,
                    boolean prescriptionRequired, boolean controlled, BigDecimal unitCost, Amounts sold, Amounts returned) {}

    private final SalesReturnRepository returns;
    private final StockService stock;
    private final OverrideApprovals overrides;
    private final DocumentNumbers numbers;
    private final BsCalendar calendar;
    private final Settings settings;
    private final AuditLog audit;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    SalesReturnService(SalesReturnRepository returns, StockService stock, OverrideApprovals overrides, DocumentNumbers numbers,
                       BsCalendar calendar, Settings settings, AuditLog audit, JdbcTemplate jdbc, Clock clock) {
        this.returns = returns;
        this.stock = stock;
        this.overrides = overrides;
        this.numbers = numbers;
        this.calendar = calendar;
        this.settings = settings;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public Outcome complete(long locationId, ReturnRequest r) {
        String clientRef = r.clientRef() == null ? "" : r.clientRef().strip();
        if (!CLIENT_REF.matcher(clientRef).matches()) {
            throw violations(List.of(new Problem(0, SaleService.CLIENT_REF_INVALID)), List.of());
        }
        if (r.invoiceId() == null) throw violations(List.of(new Problem(0, INVOICE_REQUIRED)), List.of());
        lock("sales.invoice:" + r.invoiceId());                           // R1: one return of this invoice at a time
        Optional<SalesReturn> done = returns.findByLocationIdAndClientRef(locationId, clientRef);
        if (done.isPresent()) return new Outcome(view(done.get()), false);   // R2

        Invoice inv = invoice(locationId, r.invoiceId()).orElseThrow(() ->
                new BusinessException(SalesErrors.SALES_INVOICE_NOT_FOUND, "No such invoice here.", Map.of()));
        Map<Long, SoldLine> sold = soldLines(inv.id());
        stock.lockProducts(sold.values().stream().map(SoldLine::productId).toList());

        List<Problem> problems = new ArrayList<>();
        List<Shortage> shortages = new ArrayList<>();
        String reason = clean(r.reason());
        if (reason == null) problems.add(new Problem(0, REASON_REQUIRED));
        List<ReturnLineRequest> req = r.lines() == null ? List.of() : r.lines();
        if (req.isEmpty()) problems.add(new Problem(0, NO_LINES));
        if (req.size() > SaleService.MAX_LINES) problems.add(new Problem(0, TOO_MANY_LINES));

        LocalDate today = LocalDate.now(clock.withZone(SaleService.NEPAL));
        boolean approval = !ReturnMath.withinWindow(inv.invoiceDate(), today, settings.intValue(SettingKey.SALES_RETURN_WINDOW_DAYS));
        Long quarantine = null;
        boolean quarantineLooked = false;
        Set<Long> seen = new HashSet<>();
        List<SalesReturnLine.Data> lines = new ArrayList<>();
        BigDecimal gross = BigDecimal.ZERO, discount = BigDecimal.ZERO, taxable = BigDecimal.ZERO, exempt = BigDecimal.ZERO,
                vat = BigDecimal.ZERO, total = BigDecimal.ZERO, cost = BigDecimal.ZERO;
        boolean costKnown = true;

        for (int i = 0; i < Math.min(req.size(), SaleService.MAX_LINES); i++) {
            int n = i + 1;
            ReturnLineRequest l = req.get(i);
            SoldLine s = l.invoiceLineId() == null ? null : sold.get(l.invoiceLineId());
            if (s == null) { problems.add(new Problem(n, LINE_NOT_ON_INVOICE)); continue; }
            if (!seen.add(s.id())) { problems.add(new Problem(n, DUPLICATE_LINE)); continue; }
            Destination dest = destination(l.destination());
            if (dest == null) { problems.add(new Problem(n, DESTINATION_INVALID)); continue; }
            BigDecimal baseQty = l.qty() == null ? null : l.qty().multiply(s.packSize()).stripTrailingZeros();
            if (baseQty == null || baseQty.signum() <= 0 || baseQty.scale() > 3) { problems.add(new Problem(n, QTY_INVALID)); continue; }
            BigDecimal left = s.sold().baseQty().subtract(s.returned().baseQty());
            if (baseQty.compareTo(left) > 0) {
                problems.add(new Problem(n, QTY_EXCEEDS_RETURNABLE));
                shortages.add(new Shortage(n, left.divide(s.packSize(), 4, RoundingMode.HALF_UP).stripTrailingZeros()));
                continue;
            }
            if (s.batchExpiry() != null && s.batchExpiry().isBefore(today)) dest = Destination.QUARANTINE;     // R7
            long to = locationId;
            if (dest == Destination.QUARANTINE) {
                if (!quarantineLooked) { quarantine = quarantineOf(locationId); quarantineLooked = true; }
                if (quarantine == null) { problems.add(new Problem(n, QUARANTINE_LOCATION_MISSING)); continue; }
                to = quarantine;
            }
            approval |= s.prescriptionRequired() || s.controlled();                                          // R3
            Share share = ReturnMath.share(s.sold(), s.returned(), baseQty, s.vatable());
            gross = gross.add(share.gross());
            discount = discount.add(share.discount());
            taxable = taxable.add(share.taxable());
            if (!s.vatable()) exempt = exempt.add(share.net());
            vat = vat.add(share.vat());
            total = total.add(share.net());
            if (s.unitCost() == null) costKnown = false;
            else cost = cost.add(s.unitCost().multiply(baseQty));
            lines.add(new SalesReturnLine.Data(s.id(), s.productId(), s.batchId(), l.qty(), dest.name(), to, s.unitCost(), share));
        }

        List<RefundRequest> refundReq = r.refunds() == null ? List.of() : r.refunds();
        List<Refund> refunds = refundReq.stream().map(x -> new Refund(method(x.method()), x.amount())).toList();
        if (problems.isEmpty()) {
            if (total.signum() <= 0) problems.add(new Problem(0, NOTHING_TO_REFUND));
            else ReturnMath.refundViolations(refunds, total, refundable(inv)).forEach(c -> problems.add(new Problem(0, c)));
        }
        if (!problems.isEmpty()) throw violations(problems, shortages);

        List<String> used = new ArrayList<>();
        if (approval) {                                                   // consumed last: a refused return keeps the token
            if (blank(r.overrideToken()) || !overrides.consume(r.overrideToken(), OverrideAction.RETURN, "RETURN:" + clientRef,
                    locationId, currentUser().getUserId())) {
                throw new BusinessException(SalesErrors.OVERRIDE_REQUIRED, "A supervisor must approve this return.",
                        Map.of("action", OverrideAction.RETURN.name()));
            }
            used.add(OverrideAction.RETURN.name());
        }

        String docNo = numbers.next(inv.companyId(), inv.branchId(), DocType.SALES_RETURN, calendar.toBs(today)).value();
        SalesReturn ret = new SalesReturn(new SalesReturn.Header(docNo, inv.companyId(), inv.branchId(), locationId, inv.id(),
                clientRef, today, reason, gross, discount, taxable, exempt, vat, total,
                costKnown ? cost.setScale(2, RoundingMode.HALF_UP) : null, used.isEmpty() ? null : String.join(",", used)));
        List<SalesReturnLine> saved = lines.stream().map(ret::addLine).toList();
        for (int i = 0; i < refunds.size(); i++) {
            ret.addRefund(refunds.get(i).method().name(), refunds.get(i).amount(), clean(refundReq.get(i).reference()));
        }
        returns.saveAndFlush(ret);

        for (SalesReturnLine line : saved) {                              // every ledger row points at its credit-note line
            stock.returnInto(new ReturnIn(line.getToLocationId(), line.getBatchId(), new Qty(line.getBaseQty().stripTrailingZeros()),
                    MovementType.CUSTOMER_RETURN, new DocRef(DOC_TYPE, ret.getId(), line.getId()), "CN " + docNo));
        }
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("docNo", docNo);
        after.put("invoice", inv.docNo());
        after.put("total", total);
        if (!used.isEmpty()) after.put("overrides", used);
        audit.record(AuditEvent.of(AuditAction.SALES_RETURN_ISSUED).entity("SalesReturn", ret.getId()).after(after));
        return new Outcome(view(ret), true);
    }

    @Transactional(readOnly = true)
    public ReturnView get(long locationId, long id) {
        return view(returns.findById(id).filter(x -> x.getLocationId() == locationId).orElseThrow(() ->
                new BusinessException(SalesErrors.SALES_RETURN_NOT_FOUND, "No such credit note here.", Map.of())));
    }

    // ---- reads ----

    private Optional<Invoice> invoice(long locationId, long id) {
        return jdbc.query("""
                SELECT id, doc_no, company_id, branch_id, invoice_date, change_amount
                FROM dbo.sales_invoice WHERE id = ? AND location_id = ?""", (rs, i) -> new Invoice(rs.getLong("id"),
                rs.getString("doc_no"), rs.getLong("company_id"), rs.getLong("branch_id"),
                rs.getDate("invoice_date").toLocalDate(), rs.getBigDecimal("change_amount")), id, locationId).stream().findFirst();
    }

    /** Each invoice line with what has already come back from it (R1/R4). The batch's current expiry decides R7. */
    Map<Long, SoldLine> soldLines(long invoiceId) {
        Map<Long, SoldLine> out = new LinkedHashMap<>();
        jdbc.query("""
                SELECT il.id, il.product_id, il.batch_id, b.expiry_date AS batch_expiry, il.pack_size, il.vatable,
                       il.prescription_required, p.controlled_class, il.unit_cost, il.base_qty, il.gross_amount,
                       il.net_amount, il.vat_amount,
                       COALESCE(r.base_qty, 0) AS r_base, COALESCE(r.gross, 0) AS r_gross,
                       COALESCE(r.net, 0) AS r_net, COALESCE(r.vat, 0) AS r_vat
                FROM dbo.sales_invoice_line il
                JOIN dbo.product p ON p.id = il.product_id
                JOIN dbo.batch b ON b.id = il.batch_id
                LEFT JOIN (SELECT sales_invoice_line_id, SUM(base_qty) AS base_qty, SUM(gross_amount) AS gross,
                                  SUM(net_amount) AS net, SUM(vat_amount) AS vat
                           FROM dbo.sales_return_line GROUP BY sales_invoice_line_id) r ON r.sales_invoice_line_id = il.id
                WHERE il.sales_invoice_id = ?
                ORDER BY il.line_no""", rs -> {
            Date expiry = rs.getDate("batch_expiry");
            out.put(rs.getLong("id"), new SoldLine(rs.getLong("id"), rs.getLong("product_id"), rs.getLong("batch_id"),
                    expiry == null ? null : expiry.toLocalDate(), rs.getBigDecimal("pack_size"), rs.getBoolean("vatable"),
                    rs.getBoolean("prescription_required"), !"NONE".equals(rs.getString("controlled_class")),
                    rs.getBigDecimal("unit_cost"),
                    new Amounts(rs.getBigDecimal("base_qty"), rs.getBigDecimal("gross_amount"), rs.getBigDecimal("net_amount"),
                            rs.getBigDecimal("vat_amount")),
                    new Amounts(rs.getBigDecimal("r_base"), rs.getBigDecimal("r_gross"), rs.getBigDecimal("r_net"),
                            rs.getBigDecimal("r_vat"))));
        }, invoiceId);
        return out;
    }

    /** R6: per method, what it paid less what it already refunded; cash also less the change given. */
    Map<Method, BigDecimal> refundable(Invoice inv) {
        Map<Method, BigDecimal> out = new EnumMap<>(Method.class);
        jdbc.query("SELECT method, SUM(amount) AS paid FROM dbo.sales_payment WHERE sales_invoice_id = ? GROUP BY method",
                rs -> { out.merge(Method.valueOf(rs.getString("method")), rs.getBigDecimal("paid"), BigDecimal::add); }, inv.id());
        out.computeIfPresent(Method.CASH, (m, v) -> v.subtract(inv.change() == null ? BigDecimal.ZERO : inv.change()));
        jdbc.query("""
                SELECT rf.method, SUM(rf.amount) AS refunded FROM dbo.sales_refund rf
                JOIN dbo.sales_return sr ON sr.id = rf.sales_return_id
                WHERE sr.sales_invoice_id = ? GROUP BY rf.method""",
                rs -> { out.merge(Method.valueOf(rs.getString("method")), rs.getBigDecimal("refunded").negate(), BigDecimal::add); },
                inv.id());
        return out;
    }

    /** R7: the branch's active quarantine location, lowest id first; null when there is none. */
    private Long quarantineOf(long locationId) {
        return jdbc.query("""
                SELECT TOP (1) q.id FROM dbo.location q JOIN dbo.location s ON s.branch_id = q.branch_id
                WHERE s.id = ? AND q.location_type = 'QUARANTINE' AND q.is_active = 1 ORDER BY q.id""",
                (rs, i) -> rs.getLong("id"), locationId).stream().findFirst().orElse(null);
    }

    // ---- helpers ----

    private static Destination destination(String raw) {
        try {
            return raw == null ? null : Destination.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Method method(String raw) {
        try {
            return raw == null ? null : Method.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Applock owned by the transaction; the table read opens it first (standards: SQL Server traps). */
    private void lock(String resource) {
        Integer rc = jdbc.queryForObject("""
                SET NOCOUNT ON;
                DECLARE @rc INT, @touch BIGINT;
                SELECT TOP (1) @touch = id FROM dbo.sales_invoice;
                EXEC @rc = sp_getapplock @Resource = ?, @LockMode = 'Exclusive', @LockOwner = 'Transaction', @LockTimeout = 10000;
                SELECT @rc;""", Integer.class, resource);
        if (rc == null || rc < 0) throw new CannotAcquireLockException("Could not lock " + resource + " (rc=" + rc + ")");
    }

    private ReturnView view(SalesReturn ret) {
        record Info(String product, String pack, String batch, LocalDate expiry) {}
        Map<Long, Info> info = new HashMap<>();
        jdbc.query("""
                SELECT il.id, p.name, il.pack_name, il.batch_no, il.expiry_date FROM dbo.sales_invoice_line il
                JOIN dbo.product p ON p.id = il.product_id WHERE il.sales_invoice_id = ?""", rs -> {
            Date e = rs.getDate("expiry_date");
            info.put(rs.getLong("id"), new Info(rs.getString("name"), rs.getString("pack_name"), rs.getString("batch_no"),
                    e == null ? null : e.toLocalDate()));
        }, ret.getSalesInvoiceId());
        String invoiceDocNo = jdbc.queryForObject("SELECT doc_no FROM dbo.sales_invoice WHERE id = ?", String.class,
                ret.getSalesInvoiceId());
        List<ReturnLineView> lines = ret.getLines().stream().map(l -> {
            Info x = info.getOrDefault(l.getSalesInvoiceLineId(), new Info(null, null, null, null));
            return new ReturnLineView(l.getLineNo(), l.getSalesInvoiceLineId(), l.getProductId(), x.product(), x.pack(),
                    x.batch(), x.expiry(), l.getQty(), l.getBaseQty(), l.getGrossAmount(), l.getDiscountAmount(),
                    l.getVatAmount(), l.getNetAmount(), l.getDestination(), l.getToLocationId());
        }).toList();
        return new ReturnView(ret.getId(), ret.getDocNo(), ret.getReturnDate(), ret.getCreatedAt(), ret.getCreatedBy(),
                ret.getLocationId(), ret.getSalesInvoiceId(), invoiceDocNo, ret.getReason(), lines,
                new Totals(ret.getGrossAmount(), ret.getDiscountAmount(), ret.getTaxableAmount(), ret.getExemptAmount(),
                        ret.getVatAmount(), ret.getTotalAmount()),
                ret.getRefunds().stream().map(f -> new RefundView(f.getMethod(), f.getAmount(), f.getReference())).toList(),
                ret.getOverridesUsed());
    }
}