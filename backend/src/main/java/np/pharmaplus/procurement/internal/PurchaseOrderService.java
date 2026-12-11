package np.pharmaplus.procurement.internal;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import np.pharmaplus.catalog.api.ProductCatalog;
import np.pharmaplus.catalog.api.ProductCatalog.PackFacts;
import np.pharmaplus.catalog.api.VatCategory;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.api.ScopeTarget;
import np.pharmaplus.procurement.api.ProcurementErrors;
import np.pharmaplus.procurement.api.PurchaseOrderDtos.*;
import np.pharmaplus.procurement.api.PurchaseOrderStatus;
import np.pharmaplus.procurement.api.SupplierDtos.PageView;
import np.pharmaplus.procurement.internal.PurchaseLineMath.LineAmounts;
import np.pharmaplus.procurement.internal.PurchaseLineMath.Totals;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.numbering.DocType;
import np.pharmaplus.shared.numbering.DocumentNumbers;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.shared.settings.Settings;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

import static np.pharmaplus.procurement.api.PurchaseOrderStatus.*;

/** ADR-022 P6. No stock effect; goods receipts (File 4) move PARTIAL/RECEIVED and received quantities. */
@Service
@Transactional
class PurchaseOrderService {

    static final ZoneId NEPAL = ZoneId.of("Asia/Kathmandu");
    static final String ENTITY = "PurchaseOrder";
    static final int MAX_LINES = 200;

    static final String SUPPLIER_REQUIRED = "SUPPLIER_REQUIRED";
    static final String SUPPLIER_UNKNOWN = "SUPPLIER_UNKNOWN";
    static final String SUPPLIER_INACTIVE = "SUPPLIER_INACTIVE";
    static final String EXPECTED_DATE_IN_PAST = "EXPECTED_DATE_IN_PAST";
    static final String NO_LINES = "NO_LINES";
    static final String TOO_MANY_LINES = "TOO_MANY_LINES";
    static final String PRODUCT_REQUIRED = "PRODUCT_REQUIRED";
    static final String PACK_REQUIRED = "PACK_REQUIRED";
    static final String PACK_NOT_FOR_PRODUCT = "PACK_NOT_FOR_PRODUCT";
    static final String PACK_NOT_PURCHASABLE = "PACK_NOT_PURCHASABLE";
    static final String PRODUCT_INACTIVE = "PRODUCT_INACTIVE";
    static final String DUPLICATE_LINE = "DUPLICATE_LINE";

    record Violation(int line, String code) {}

    private final PurchaseOrderRepository orders;
    private final SupplierRepository suppliers;
    private final ProductCatalog catalog;
    private final OrganizationHierarchy hierarchy;
    private final DocumentNumbers numbers;
    private final BsCalendar calendar;
    private final Settings settings;
    private final AuditLog audit;
    private final NamedParameterJdbcTemplate jdbc;
    private final EntityManager em;
    private final Clock clock;

    PurchaseOrderService(PurchaseOrderRepository orders, SupplierRepository suppliers, ProductCatalog catalog,
                         OrganizationHierarchy hierarchy, DocumentNumbers numbers, BsCalendar calendar, Settings settings,
                         AuditLog audit, NamedParameterJdbcTemplate jdbc, EntityManager em, Clock clock) {
        this.orders = orders;
        this.suppliers = suppliers;
        this.catalog = catalog;
        this.hierarchy = hierarchy;
        this.numbers = numbers;
        this.calendar = calendar;
        this.settings = settings;
        this.audit = audit;
        this.jdbc = jdbc;
        this.em = em;
        this.clock = clock;
    }

    // ---- reads ----

    @Transactional(readOnly = true)
    PageView<OrderSummary> list(long locationId, PurchaseOrderStatus status, Long supplierId, int page, int size) {
        var found = orders.search(locationId, status, supplierId, PageRequest.of(Math.max(page, 0),
                Math.clamp(size, 1, 100), Sort.by(Sort.Direction.DESC, "id")));
        Map<Long, Supplier> byId = suppliersOf(found.getContent().stream().map(PurchaseOrder::getSupplierId).toList());
        return new PageView<>(found.map(o -> new OrderSummary(o.getId(), o.getDocNo(), o.getStatus(), o.getSupplierId(),
                byId.containsKey(o.getSupplierId()) ? byId.get(o.getSupplierId()).getName() : null, o.getOrderDate(),
                o.getExpectedDate(), o.getCreatedBy(), o.getCreatedAt(), o.getVersion())).getContent(),
                found.getNumber(), found.getSize(), found.getTotalElements());
    }

    @Transactional(readOnly = true)
    OrderView get(long locationId, long id) {
        return view(orders.findById(id).filter(o -> o.getLocationId() == locationId).orElseThrow(this::notFound));
    }

    // ---- changes ----

    OrderView create(long locationId, CreateOrderRequest r) {
        ScopeTarget target = target(locationId);
        List<PurchaseOrderLine.Data> lines = validate(r.supplierId(), r.expectedDate(), r.lines());
        PurchaseOrder order = new PurchaseOrder(target.companyId(), locationId);
        order.setHeader(r.supplierId(), r.expectedDate(), clean(r.note()));
        for (int i = 0; i < lines.size(); i++) order.addLine(i + 1, lines.get(i));
        orders.saveAndFlush(order);
        record(AuditAction.PURCHASE_ORDER_CREATED, order);
        return view(order);
    }

    OrderView update(long locationId, long id, UpdateOrderRequest r) {
        PurchaseOrder order = lockForChange(locationId, id, r.version());
        if (order.getStatus() != DRAFT) throw state(order, "EDIT");
        List<PurchaseOrderLine.Data> lines = validate(r.supplierId(), r.expectedDate(), r.lines());
        order.setHeader(r.supplierId(), r.expectedDate(), clean(r.note()));
        order.getLines().clear();
        orders.flush();                                    // deletes before inserts: (order, line_no) is unique
        for (int i = 0; i < lines.size(); i++) order.addLine(i + 1, lines.get(i));
        orders.flush();
        record(AuditAction.PURCHASE_ORDER_UPDATED, order);
        return view(order);
    }

    /** DRAFT → ORDERED: re-checked (supplier/products may have changed), numbered, dated today. */
    OrderView order(long locationId, long id, Long version) {
        PurchaseOrder order = lockForChange(locationId, id, version);
        if (order.getStatus() != DRAFT) throw state(order, ORDERED.name());
        validate(order.getSupplierId(), order.getExpectedDate(), requests(order));
        ScopeTarget t = target(locationId);
        LocalDate today = today();
        String docNo = numbers.next(t.companyId(), t.branchId(), DocType.PURCHASE_ORDER, calendar.toBs(today)).value();
        order.order(docNo, today, currentUser(), Instant.now(clock));
        orders.flush();
        record(AuditAction.PURCHASE_ORDER_ORDERED, order);
        return view(order);
    }

    /** Nothing received yet: DRAFT or ORDERED → CANCELLED. */
    OrderView cancel(long locationId, long id, Long version) {
        PurchaseOrder order = lockForChange(locationId, id, version);
        if (order.getStatus() != DRAFT && order.getStatus() != ORDERED) throw state(order, CANCELLED.name());
        order.end(CANCELLED, currentUser(), Instant.now(clock));
        orders.flush();
        record(AuditAction.PURCHASE_ORDER_CANCELLED, order);
        return view(order);
    }

    /** Partly received and nothing more is coming: PARTIAL → CLOSED. */
    OrderView close(long locationId, long id, Long version) {
        PurchaseOrder order = lockForChange(locationId, id, version);
        if (order.getStatus() != PARTIAL) throw state(order, CLOSED.name());
        order.end(CLOSED, currentUser(), Instant.now(clock));
        orders.flush();
        record(AuditAction.PURCHASE_ORDER_CLOSED, order);
        return view(order);
    }

    // ---- validation ----

    private List<PurchaseOrderLine.Data> validate(Long supplierId, LocalDate expectedDate, List<OrderLineRequest> lines) {
        List<Violation> found = new ArrayList<>();
        if (supplierId == null) found.add(new Violation(0, SUPPLIER_REQUIRED));
        else {
            Optional<Supplier> supplier = suppliers.findById(supplierId);
            if (supplier.isEmpty()) found.add(new Violation(0, SUPPLIER_UNKNOWN));
            else if (!supplier.get().isActive()) found.add(new Violation(0, SUPPLIER_INACTIVE));
        }
        if (expectedDate != null && expectedDate.isBefore(today())) found.add(new Violation(0, EXPECTED_DATE_IN_PAST));
        if (lines == null || lines.isEmpty()) found.add(new Violation(0, NO_LINES));
        else if (lines.size() > MAX_LINES) found.add(new Violation(0, TOO_MANY_LINES));

        List<PurchaseOrderLine.Data> data = new ArrayList<>();
        Set<Long> packs = new HashSet<>();
        BigDecimal vatRate = vatRate();
        for (int i = 0; lines != null && i < lines.size() && i < MAX_LINES; i++) {
            int n = i + 1;
            OrderLineRequest l = lines.get(i);
            if (l.productId() == null) { found.add(new Violation(n, PRODUCT_REQUIRED)); continue; }
            if (l.packUnitId() == null) { found.add(new Violation(n, PACK_REQUIRED)); continue; }
            Optional<PackFacts> pack = catalog.pack(l.productId(), l.packUnitId());
            if (pack.isEmpty()) { found.add(new Violation(n, PACK_NOT_FOR_PRODUCT)); continue; }
            PackFacts p = pack.get();
            if (!p.productActive()) found.add(new Violation(n, PRODUCT_INACTIVE));
            if (!p.purchasable() || !p.packActive()) found.add(new Violation(n, PACK_NOT_PURCHASABLE));
            if (!packs.add(p.packId())) found.add(new Violation(n, DUPLICATE_LINE));
            boolean vatable = p.vatCategory() == VatCategory.STANDARD;
            BigDecimal free = l.freeQty() == null ? BigDecimal.ZERO : l.freeQty();
            BigDecimal discount = l.discountPercent() == null ? BigDecimal.ZERO : l.discountPercent();
            var math = new PurchaseLineMath.LineInput(l.qty(), free, p.packSize(), l.rate(), discount, vatable, vatRate);
            PurchaseLineMath.violations(math).forEach(code -> found.add(new Violation(n, code)));
            data.add(new PurchaseOrderLine.Data(p.productId(), p.packId(), p.packName(), p.packSize(), vatable, l.qty(),
                    free, l.rate(), discount));
        }
        if (!found.isEmpty()) throw violations(found);
        return data;
    }

    private static List<OrderLineRequest> requests(PurchaseOrder order) {
        return order.getLines().stream().map(l -> new OrderLineRequest(l.getProductId(), l.getPackUnitId(), l.getQty(),
                l.getFreeQty(), l.getRate(), l.getDiscountPercent())).toList();
    }

    /** Row lock + the caller's version (409 if stale) + force a version bump (line-only edits don't dirty the parent). */
    private PurchaseOrder lockForChange(long locationId, long id, Long version) {
        PurchaseOrder order = orders.lockById(id).filter(o -> o.getLocationId() == locationId).orElseThrow(this::notFound);
        if (version == null || order.getVersion() != version + 1) {   // FORCE_INCREMENT bumps as it locks
            throw new ObjectOptimisticLockingFailureException(PurchaseOrder.class, id);
        }
        em.lock(order, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        return order;
    }

    private ScopeTarget target(long locationId) {
        return hierarchy.targetOf(AccessScope.location(locationId)).orElseThrow(this::notFound);
    }

    // ---- views ----

    private OrderView view(PurchaseOrder o) {
        BigDecimal vatRate = vatRate();
        Map<Long, String[]> products = productNames(o.getLines().stream().map(PurchaseOrderLine::getProductId).toList());
        Totals totals = Totals.ZERO;
        List<OrderLineView> lines = new ArrayList<>();
        for (PurchaseOrderLine l : o.getLines()) {
            LineAmounts a = PurchaseLineMath.amounts(l.mathInput(vatRate));
            totals = totals.plus(a);
            String[] p = products.getOrDefault(l.getProductId(), new String[] {null, null});
            lines.add(new OrderLineView(l.getId(), l.getLineNo(), l.getProductId(), p[0], p[1], l.getPackUnitId(), l.getPackName(),
            l.getPackSize(), l.isVatable(), l.getQty(), l.getFreeQty(), l.getRate(), l.getDiscountPercent(),
            l.getReceivedQty(), new Amounts(a.gross(), a.discount(), a.net(), a.vat(), a.total())));
        }
        Supplier s = suppliers.findById(o.getSupplierId()).orElse(null);
        return new OrderView(o.getId(), o.getDocNo(), o.getStatus(), o.getLocationId(), o.getSupplierId(),
                s == null ? null : s.getName(), s == null ? null : s.getPanVatNo(), o.getOrderDate(), o.getExpectedDate(),
                o.getNote(), o.getCreatedBy(), o.getCreatedAt(), o.getOrderedBy(), o.getOrderedAt(), o.getClosedBy(),
                o.getClosedAt(), o.getVersion(), vatRate, lines,
                new Amounts(totals.gross(), totals.discount(), totals.net(), totals.vat(), totals.total()));
    }

    /** Read join for names (as ADR-021 S13): writes never touch catalogue tables. */
    private Map<Long, String[]> productNames(Collection<Long> ids) {
        Map<Long, String[]> names = new HashMap<>();
        if (ids.isEmpty()) return names;
        jdbc.query("SELECT id, code, name FROM dbo.product WHERE id IN (:ids)", Map.of("ids", new HashSet<>(ids)),
                rs -> { names.put(rs.getLong("id"), new String[] {rs.getString("code"), rs.getString("name")}); });
        return names;
    }

    private Map<Long, Supplier> suppliersOf(Collection<Long> ids) {
        Map<Long, Supplier> byId = new HashMap<>();
        suppliers.findAllById(new HashSet<>(ids)).forEach(s -> byId.put(s.getId(), s));
        return byId;
    }

    // ---- helpers ----

    private BigDecimal vatRate() {
        return BigDecimal.valueOf(settings.intValue(SettingKey.TAX_VAT_RATE_PERCENT));
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(NEPAL));
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static String currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p) return p.getUsername();
        throw new IllegalStateException("Purchase orders need a signed-in user");
    }

    private void record(AuditAction action, PurchaseOrder o) {
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", o.getStatus().name());
        after.put("docNo", o.getDocNo());
        after.put("supplierId", o.getSupplierId());
        after.put("locationId", o.getLocationId());
        after.put("lines", o.getLines().size());
        audit.record(AuditEvent.of(action).entity(ENTITY, o.getId()).after(after));
    }

    private BusinessException notFound() {
        return new BusinessException(ProcurementErrors.PURCHASE_ORDER_NOT_FOUND, "No such purchase order here.", Map.of());
    }

    private static BusinessException state(PurchaseOrder o, String target) {
        return new BusinessException(ProcurementErrors.PURCHASE_ORDER_STATE, "A " + o.getStatus() + " order can't do that.",
                Map.of("status", o.getStatus().name(), "target", target));
    }

    private static BusinessException violations(List<Violation> found) {
        return new BusinessException(ProcurementErrors.PROCUREMENT_RULES_VIOLATED, "The purchase order breaks the rules.",
                Map.of("violations", found.stream().map(Violation::code).distinct().toList(),
                        "lines", found.stream().map(v -> Map.of("line", v.line(), "code", v.code())).toList()));
    }
}