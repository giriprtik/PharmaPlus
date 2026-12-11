package np.pharmaplus.sales.internal;

import np.pharmaplus.catalog.api.ProductCatalog;
import np.pharmaplus.catalog.api.ProductCatalog.PackFacts;
import np.pharmaplus.catalog.api.VatCategory;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.OverrideAction;
import np.pharmaplus.identity.api.OverrideApprovals;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.api.ScopeTarget;
import np.pharmaplus.inventory.api.BatchValues;
import np.pharmaplus.inventory.api.FefoAllocator;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.sales.api.SaleDtos.*;
import np.pharmaplus.sales.api.SalesErrors;
import np.pharmaplus.sales.internal.SaleMath.LineAmounts;
import np.pharmaplus.sales.internal.SaleMath.Method;
import np.pharmaplus.sales.internal.SaleMath.Tender;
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
import np.pharmaplus.shared.text.AmountInWords;
import np.pharmaplus.shared.calendar.BsDate;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Pattern;

/** ADR-023. quote = price + plan, no stock change; complete = the same under product locks, then issue per batch. */
@Service
@Transactional
class SaleService {

    static final ZoneId NEPAL = ZoneId.of("Asia/Kathmandu");
    static final String DOC_TYPE = "SALES_INVOICE";
    static final int MAX_LINES = 100;

    static final String CLIENT_REF_INVALID = "CLIENT_REF_INVALID";
    static final String LOCATION_NOT_FOR_SALE = "LOCATION_NOT_FOR_SALE";
    static final String NO_LINES = "NO_LINES";
    static final String TOO_MANY_LINES = "TOO_MANY_LINES";
    static final String PRODUCT_REQUIRED = "PRODUCT_REQUIRED";
    static final String PACK_REQUIRED = "PACK_REQUIRED";
    static final String PACK_NOT_FOR_PRODUCT = "PACK_NOT_FOR_PRODUCT";
    static final String PACK_NOT_SELLABLE = "PACK_NOT_SELLABLE";
    static final String PRODUCT_INACTIVE = "PRODUCT_INACTIVE";
    static final String INSUFFICIENT_STOCK = "INSUFFICIENT_STOCK";
    static final String PRESCRIBER_REQUIRED = "PRESCRIBER_REQUIRED";
    static final String CUSTOMER_PAN_INVALID = "CUSTOMER_PAN_INVALID";
    static final String DISCOUNT_INVALID = "DISCOUNT_INVALID";

    private static final Pattern CLIENT_REF = Pattern.compile("[A-Za-z0-9-]{8,36}");
    private static final Pattern PAN = Pattern.compile("[0-9]{9}");

    /** Everything a sale needs, priced; problems listed rather than thrown (quote shows them, complete throws). */
    record Priced(List<SalesInvoiceLine.Data> lines, SaleMath.Totals totals, BigDecimal vatRate, boolean prescriberRequired,
                  boolean discountOverride, boolean belowCostOverride, List<Problem> problems, List<Shortage> shortages) {}

    private final SalesInvoiceRepository invoices;
    private final ProductCatalog catalog;
    private final FefoAllocator fefo;
    private final BatchValues batchValues;
    private final StockService stock;
    private final OverrideApprovals overrides;
    private final OrganizationHierarchy hierarchy;
    private final DocumentNumbers numbers;
    private final BsCalendar calendar;
    private final Settings settings;
    private final AuditLog audit;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    SaleService(SalesInvoiceRepository invoices, ProductCatalog catalog, FefoAllocator fefo, BatchValues batchValues,
                StockService stock, OverrideApprovals overrides, OrganizationHierarchy hierarchy, DocumentNumbers numbers,
                BsCalendar calendar, Settings settings, AuditLog audit, JdbcTemplate jdbc, Clock clock) {
        this.invoices = invoices;
        this.catalog = catalog;
        this.fefo = fefo;
        this.batchValues = batchValues;
        this.stock = stock;
        this.overrides = overrides;
        this.hierarchy = hierarchy;
        this.numbers = numbers;
        this.calendar = calendar;
        this.settings = settings;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    // ---- quote: read only ----

    @Transactional(readOnly = true)
    public QuoteView quote(long locationId, SaleRequest r) {
        Priced p = price(locationId, r);
        return new QuoteView(views(p.lines()), totals(p.totals()), p.vatRate(), p.prescriberRequired(), p.discountOverride(),
                p.belowCostOverride(), p.problems(), p.shortages());
    }

    // ---- complete ----

    record Outcome(InvoiceView invoice, boolean created) {}

    public InvoiceView complete(long locationId, SaleRequest r) {
        return completeSale(locationId, r).invoice();
    }

    /** S2: created=false when this cart was already issued (the API answers 200 instead of 201). */
    public Outcome completeSale(long locationId, SaleRequest r) {
        String clientRef = r.clientRef() == null ? "" : r.clientRef().strip();
        if (!CLIENT_REF.matcher(clientRef).matches()) throw violations(List.of(new Problem(0, CLIENT_REF_INVALID)), List.of());
        lockClientRef(locationId, clientRef);
        Optional<SalesInvoice> done = invoices.findByLocationIdAndClientRef(locationId, clientRef);
        if (done.isPresent()) return new Outcome(view(done.get()), false);                  // S2: a retry returns what was issued

        ScopeTarget target = hierarchy.targetOf(AccessScope.location(locationId))
                .orElseThrow(() -> violations(List.of(new Problem(0, LOCATION_NOT_FOR_SALE)), List.of()));
        if (r.lines() != null) {
            stock.lockProducts(r.lines().stream().map(SaleLineRequest::productId).filter(Objects::nonNull).toList());
        }
        Priced p = price(locationId, r);                                  // under the locks: plan == what issue takes
        if (!p.problems().isEmpty()) throw violations(p.problems(), p.shortages());

        List<Tender> tenders = tenders(r.payments());
        List<String> paymentProblems = SaleMath.paymentViolations(tenders, p.totals().total());
        if (!paymentProblems.isEmpty()) throw violations(paymentProblems.stream().map(c -> new Problem(0, c)).toList(), List.of());

        PharmaUserPrincipal user = currentUser();
        List<String> used = new ArrayList<>();
        if (p.discountOverride()) consume(r.discountOverrideToken(), OverrideAction.DISCOUNT_ABOVE_LIMIT, clientRef, locationId, user, used);
        if (p.belowCostOverride()) consume(r.belowCostOverrideToken(), OverrideAction.BELOW_COST_SALE, clientRef, locationId, user, used);

        SaleMath.Payment payment = SaleMath.payment(tenders, p.totals().total());
        LocalDate today = today();
        String docNo = numbers.next(target.companyId(), target.branchId(), DocType.SALES_INVOICE, calendar.toBs(today)).value();
        SalesInvoice invoice = new SalesInvoice(new SalesInvoice.Header(docNo, target.companyId(), target.branchId(),
                locationId, clientRef, today, clean(r.customerName()), pan(r.customerPan()), clean(r.prescriberName()),
                clean(r.prescriberNmcNo()), clean(r.patientName()), p.vatRate(), p.totals(), payment.paid(),
                payment.change(), used.isEmpty() ? null : String.join(",", used)));
        List<SalesInvoiceLine> lines = p.lines().stream().map(invoice::addLine).toList();
        for (int i = 0; i < tenders.size(); i++) {
            invoice.addPayment(tenders.get(i).method().name(), tenders.get(i).amount(), clean(r.payments().get(i).reference()));
        }
        invoices.saveAndFlush(invoice);

        for (SalesInvoiceLine line : lines) {                             // every ledger row points at its invoice line
            stock.issue(new Issue(locationId, line.getBatchId(), new Qty(line.getBaseQty().stripTrailingZeros()),
                    MovementType.ISSUE, new DocRef(DOC_TYPE, invoice.getId(), line.getId()), "SI " + docNo));
        }
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("docNo", docNo);
        after.put("total", p.totals().total());
        after.put("lines", lines.size());
        if (!used.isEmpty()) after.put("overrides", used);
        audit.record(AuditEvent.of(AuditAction.SALES_INVOICE_ISSUED).entity("SalesInvoice", invoice.getId()).after(after));
        return new Outcome(view(invoice), true);
    }

    @Transactional(readOnly = true)
    public InvoiceView get(long locationId, long id) {
        return view(invoices.findById(id).filter(i -> i.getLocationId() == locationId).orElseThrow(() ->
                new BusinessException(SalesErrors.SALES_INVOICE_NOT_FOUND, "No such invoice here.", Map.of())));
    }

    // ---- pricing ----

    private Priced price(long locationId, SaleRequest r) {
        List<Problem> problems = new ArrayList<>();
        List<Shortage> shortages = new ArrayList<>();
        if (!allowsSale(locationId)) problems.add(new Problem(0, LOCATION_NOT_FOR_SALE));
        List<SaleLineRequest> cart = r.lines() == null ? List.of() : r.lines();
        if (cart.isEmpty()) problems.add(new Problem(0, NO_LINES));
        if (cart.size() > MAX_LINES) problems.add(new Problem(0, TOO_MANY_LINES));
        BigDecimal invoiceDiscount = r.invoiceDiscountPercent();
        if (invoiceDiscount != null && (invoiceDiscount.signum() < 0 || invoiceDiscount.compareTo(BigDecimal.valueOf(100)) > 0)) {
            problems.add(new Problem(0, DISCOUNT_INVALID));
        }
        if (r.customerPan() != null && !r.customerPan().isBlank() && pan(r.customerPan()) == null) {
            problems.add(new Problem(0, CUSTOMER_PAN_INVALID));
        }

        BigDecimal vatRate = BigDecimal.valueOf(settings.intValue(SettingKey.TAX_VAT_RATE_PERCENT));
        BigDecimal limit = settings.value(SettingKey.DISCOUNT_MAX_WITHOUT_OVERRIDE_PERCENT);
        List<SalesInvoiceLine.Data> lines = new ArrayList<>();
        SaleMath.Totals totals = SaleMath.Totals.ZERO;
        boolean rx = false, discountOverride = false, belowCost = false;

        for (int i = 0; i < Math.min(cart.size(), MAX_LINES); i++) {
            int n = i + 1;
            SaleLineRequest l = cart.get(i);
            if (l.productId() == null) { problems.add(new Problem(n, PRODUCT_REQUIRED)); continue; }
            if (l.packUnitId() == null) { problems.add(new Problem(n, PACK_REQUIRED)); continue; }
            Optional<PackFacts> found = catalog.pack(l.productId(), l.packUnitId());
            if (found.isEmpty()) { problems.add(new Problem(n, PACK_NOT_FOR_PRODUCT)); continue; }
            PackFacts pack = found.get();
            if (!pack.productActive()) problems.add(new Problem(n, PRODUCT_INACTIVE));
            if (!pack.sellable() || !pack.packActive()) problems.add(new Problem(n, PACK_NOT_SELLABLE));
            BigDecimal discount = l.discountPercent() != null ? l.discountPercent()
                    : invoiceDiscount != null ? invoiceDiscount : BigDecimal.ZERO;
            var check = new SaleMath.LineInput(BigDecimal.ONE, pack.packSize(), l.qty(), discount, false, vatRate, null);
            List<String> lineProblems = SaleMath.violations(check);
            if (!lineProblems.isEmpty()) { lineProblems.forEach(c -> problems.add(new Problem(n, c))); continue; }
            if (discount.compareTo(limit) > 0) discountOverride = true;
            rx |= pack.prescriptionRequired();
            boolean vatable = pack.vatCategory() == VatCategory.STANDARD;

            BigDecimal wanted = l.qty().multiply(pack.packSize()).stripTrailingZeros();
            FefoAllocator.Plan plan = fefo.plan(locationId, l.productId(), new Qty(wanted));
            if (!plan.complete()) {
                problems.add(new Problem(n, INSUFFICIENT_STOCK));
                shortages.add(new Shortage(n, plan.covered().value()));
                continue;
            }
            Map<Long, BatchValues.Value> values = batchValues.of(plan.lines().stream().map(FefoAllocator.Line::batchId).toList());
            PackFacts base = null;
            for (FefoAllocator.Line part : plan.lines()) {
                BatchValues.Value v = values.get(part.batchId());
                BigDecimal baseQty = part.qty().value();
                // S3: express this batch's share in the chosen pack when it divides evenly, else in base units
                BigDecimal packs = baseQty.divide(pack.packSize(), 4, RoundingMode.HALF_UP);
                PackFacts priceAs = pack;
                if (packs.multiply(pack.packSize()).compareTo(baseQty) != 0) {
                    if (base == null) base = catalog.basePack(l.productId()).orElse(pack);
                    priceAs = base;
                    packs = baseQty.divide(base.packSize(), 4, RoundingMode.HALF_UP);
                }
                var in = new SaleMath.LineInput(v == null ? null : v.mrp(), priceAs.packSize(), packs, discount, vatable,
                        vatRate, v == null ? null : v.unitCost());
                List<String> priceProblems = SaleMath.violations(in);
                if (!priceProblems.isEmpty()) { priceProblems.forEach(c -> problems.add(new Problem(n, c))); continue; }
                LineAmounts a = SaleMath.amounts(in);
                belowCost |= a.belowCost();
                totals = totals.plus(a);
                lines.add(new SalesInvoiceLine.Data(n, l.productId(), priceAs.packId(), priceAs.packName(),
                        priceAs.packSize(), part.batchId(), part.batchNo(), part.expiryDate(), packs, discount, vatable,
                        pack.prescriptionRequired(), a));
            }
        }
        if (rx && (blank(r.prescriberName()) || blank(r.prescriberNmcNo()))) problems.add(new Problem(0, PRESCRIBER_REQUIRED));
        return new Priced(lines, totals, vatRate, rx, discountOverride, belowCost, problems, shortages);
    }

    // ---- helpers ----

    private void consume(String token, OverrideAction action, String clientRef, long locationId, PharmaUserPrincipal user,
                         List<String> used) {
        if (blank(token) || !overrides.consume(token, action, "SALE:" + clientRef, locationId, user.getUserId())) {
            throw new BusinessException(SalesErrors.OVERRIDE_REQUIRED, "A supervisor must approve this sale.",
                    Map.of("action", action.name()));
        }
        used.add(action.name());
    }

    private static List<Tender> tenders(List<TenderRequest> payments) {
        if (payments == null) return List.of();
        return payments.stream().map(t -> new Tender(method(t.method()), t.amount())).toList();
    }

    private static Method method(String raw) {
        try {
            return raw == null ? null : Method.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** S2: one complete per cart at a time (released at commit). The table read opens the implicit transaction
    *  first: with IMPLICIT_TRANSACTIONS, DECLARE/EXEC don't, and a Transaction-owned applock needs one (rc -999). */
    private void lockClientRef(long locationId, String clientRef) {
        Integer rc = jdbc.queryForObject("""
                SET NOCOUNT ON;
                DECLARE @rc INT, @touch BIGINT;
                SELECT TOP (1) @touch = id FROM dbo.location WHERE id = ?;
                EXEC @rc = sp_getapplock @Resource = ?, @LockMode = 'Exclusive', @LockOwner = 'Transaction', @LockTimeout = 10000;
                SELECT @rc;""", Integer.class, locationId, "sales.cart:" + locationId + ":" + clientRef);
        if (rc == null || rc < 0) {
            throw new CannotAcquireLockException("Could not lock sale " + clientRef + " (sp_getapplock rc=" + rc + ")");
        }
    }

    private boolean allowsSale(long locationId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM dbo.location WHERE id = ? AND allows_sale = 1 AND is_active = 1",
                Integer.class, locationId);
        return n != null && n > 0;
    }

    private static String pan(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String pan = raw.replaceAll("[\\s-]", "");
        return PAN.matcher(pan).matches() ? pan : null;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String clean(String s) {
        return blank(s) ? null : s.strip();
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(NEPAL));
    }

    private static PharmaUserPrincipal currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p) return p;
        throw new IllegalStateException("Sales need a signed-in user");
    }

    private static BusinessException violations(List<Problem> problems, List<Shortage> shortages) {
        return new BusinessException(SalesErrors.SALES_RULES_VIOLATED, "The sale can't be completed.",
                Map.of("violations", problems.stream().map(Problem::code).distinct().toList(),
                        "lines", problems.stream().map(p -> Map.of("line", p.line(), "code", p.code())).toList(),
                        "shortages", shortages.stream().map(s -> Map.of("line", s.line(), "available", s.available())).toList()));
    }

    // ---- views ----

    private List<SaleLineView> views(List<SalesInvoiceLine.Data> lines) {
        Map<Long, String[]> names = productNames(lines.stream().map(SalesInvoiceLine.Data::productId).toList());
        List<SaleLineView> out = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            var d = lines.get(i);
            var a = d.amounts();
            String[] p = names.getOrDefault(d.productId(), new String[] {null, null});
            out.add(new SaleLineView(i + 1, d.cartLine(), d.productId(), p[0], p[1], d.packUnitId(), d.packName(), d.packSize(),
                    d.batchId(), d.batchNo(), d.expiryDate(), d.qty(), a.baseQty(), a.unitPrice(), a.gross(),
                    d.discountPercent(), a.discount(), d.vatable(), a.vat(), a.net(), d.prescriptionRequired()));
        }
        return out;
    }

    private InvoiceView view(SalesInvoice inv) {
        Map<Long, String[]> names = productNames(inv.getLines().stream().map(SalesInvoiceLine::getProductId).toList());
        List<SaleLineView> lines = inv.getLines().stream().map(l -> {
            String[] p = names.getOrDefault(l.getProductId(), new String[] {null, null});
            return new SaleLineView(l.getLineNo(), l.getCartLine(), l.getProductId(), p[0], p[1], l.getPackUnitId(),
                    l.getPackName(), l.getPackSize(), l.getBatchId(), l.getBatchNo(), l.getExpiryDate(), l.getQty(),
                    l.getBaseQty(), l.getUnitPrice(), l.getGrossAmount(), l.getDiscountPercent(), l.getDiscountAmount(),
                    l.isVatable(), l.getVatAmount(), l.getNetAmount(), l.isPrescriptionRequired());
        }).toList();
        return new InvoiceView(inv.getId(), inv.getDocNo(), inv.getInvoiceDate(), inv.getCreatedAt(), inv.getCreatedBy(),
                inv.getLocationId(), inv.getCustomerName(), inv.getCustomerPan(), inv.getPrescriberName(),
                inv.getPrescriberNmcNo(), inv.getPatientName(), inv.getVatRate(), lines,
                new Totals(inv.getGrossAmount(), inv.getDiscountAmount(), inv.getTaxableAmount(), inv.getExemptAmount(),
                        inv.getVatAmount(), inv.getTotalAmount()),
                inv.getPayments().stream().map(pm -> new PaymentView(pm.getMethod(), pm.getAmount(), pm.getReference())).toList(),
                inv.getPaidAmount(), inv.getChangeAmount(), inv.getOverridesUsed(), bs(inv.getInvoiceDate()),
                AmountInWords.rupees(inv.getTotalAmount()), seller(inv.getLocationId()));
    }

    private static Totals totals(SaleMath.Totals t) {
        return new Totals(t.gross(), t.discount(), t.taxable(), t.exempt(), t.vat(), t.total());
    }

    private String bs(LocalDate ad) {
        BsDate d = calendar.toBs(ad);
        return "%04d-%02d-%02d".formatted(d.year(), d.month(), d.day());
    }

    private Seller seller(long locationId) {
        return jdbc.queryForObject("""
                SELECT c.name AS company_name, c.legal_name, c.pan_vat_no, c.address AS company_address, c.phone AS company_phone,
                       b.name AS branch_name, b.address AS branch_address, b.phone AS branch_phone, l.name AS location_name
                FROM dbo.location l
                JOIN dbo.branch b ON b.id = l.branch_id
                JOIN dbo.company c ON c.id = b.company_id
                WHERE l.id = ?""", (rs, i) -> new Seller(rs.getString("company_name"), rs.getString("legal_name"),
                rs.getString("pan_vat_no"), rs.getString("company_address"), rs.getString("company_phone"),
                rs.getString("branch_name"), rs.getString("branch_address"), rs.getString("branch_phone"),
                rs.getString("location_name")), locationId);
    }

    /** Read join for names (ADR-021 S13 / ADR-022 P9). */
    private Map<Long, String[]> productNames(Collection<Long> ids) {
        Map<Long, String[]> names = new HashMap<>();
        for (Long id : new HashSet<>(ids)) {
            jdbc.query("SELECT code, name FROM dbo.product WHERE id = ?",
                    rs -> { names.put(id, new String[] {rs.getString("code"), rs.getString("name")}); }, id);
        }
        return names;
    }
}