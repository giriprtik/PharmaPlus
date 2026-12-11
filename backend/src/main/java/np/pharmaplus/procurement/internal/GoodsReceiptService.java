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
import np.pharmaplus.inventory.api.InventoryErrors;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockCommands.Result;
import np.pharmaplus.inventory.api.StockCommands.Valuation;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.procurement.api.GoodsReceiptDtos.*;
import np.pharmaplus.procurement.api.GoodsReceiptStatus;
import np.pharmaplus.procurement.api.ProcurementErrors;
import np.pharmaplus.procurement.api.PurchaseOrderDtos.Amounts;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static np.pharmaplus.procurement.api.GoodsReceiptStatus.*;

/** ADR-022 P7. Posting = stock in with cost (StockService.receive + Valuation) + PO progress, all or nothing. */
@Service
@Transactional
class GoodsReceiptService {

    static final String ENTITY = "GoodsReceipt";
    static final String DOC_TYPE = "GOODS_RECEIPT";
    static final int MAX_LINES = 200;

    static final String SUPPLIER_REQUIRED = "SUPPLIER_REQUIRED";
    static final String SUPPLIER_UNKNOWN = "SUPPLIER_UNKNOWN";
    static final String SUPPLIER_INACTIVE = "SUPPLIER_INACTIVE";
    static final String INVOICE_NO_REQUIRED = "INVOICE_NO_REQUIRED";
    static final String INVOICE_NO_TOO_LONG = "INVOICE_NO_TOO_LONG";
    static final String INVOICE_DATE_REQUIRED = "INVOICE_DATE_REQUIRED";
    static final String INVOICE_DATE_IN_FUTURE = "INVOICE_DATE_IN_FUTURE";
    static final String PO_UNKNOWN = "PO_UNKNOWN";
    static final String PO_OTHER_SUPPLIER = "PO_OTHER_SUPPLIER";
    static final String PO_NOT_OPEN = "PO_NOT_OPEN";
    static final String PO_LINE_WITHOUT_ORDER = "PO_LINE_WITHOUT_ORDER";
    static final String PO_LINE_UNKNOWN = "PO_LINE_UNKNOWN";
    static final String PO_LINE_MISMATCH = "PO_LINE_MISMATCH";
    static final String OVER_RECEIPT = "OVER_RECEIPT";
    static final String NO_LINES = "NO_LINES";
    static final String TOO_MANY_LINES = "TOO_MANY_LINES";
    static final String PRODUCT_REQUIRED = "PRODUCT_REQUIRED";
    static final String PACK_REQUIRED = "PACK_REQUIRED";
    static final String PACK_NOT_FOR_PRODUCT = "PACK_NOT_FOR_PRODUCT";
    static final String PACK_NOT_PURCHASABLE = "PACK_NOT_PURCHASABLE";
    static final String PRODUCT_INACTIVE = "PRODUCT_INACTIVE";
    static final String QTY_INVALID_FOR_PACK = "QTY_INVALID_FOR_PACK";
    static final String MRP_INVALID = "MRP_INVALID";
    static final String EXPIRED_ON_RECEIPT = "EXPIRED_ON_RECEIPT";
    static final String DUPLICATE_LINE = "DUPLICATE_LINE";

    record Violation(int line, String code) {}

    record Header(Long supplierId, Long purchaseOrderId, String invoiceNo, LocalDate invoiceDate) {}

    private final GoodsReceiptRepository receipts;
    private final PurchaseOrderRepository orders;
    private final SupplierRepository suppliers;
    private final ProductCatalog catalog;
    private final StockService stock;
    private final OrganizationHierarchy hierarchy;
    private final DocumentNumbers numbers;
    private final BsCalendar calendar;
    private final Settings settings;
    private final AuditLog audit;
    private final NamedParameterJdbcTemplate jdbc;
    private final EntityManager em;
    private final Clock clock;

    GoodsReceiptService(GoodsReceiptRepository receipts, PurchaseOrderRepository orders, SupplierRepository suppliers,
                        ProductCatalog catalog, StockService stock, OrganizationHierarchy hierarchy,
                        DocumentNumbers numbers, BsCalendar calendar, Settings settings, AuditLog audit,
                        NamedParameterJdbcTemplate jdbc, EntityManager em, Clock clock) {
        this.receipts = receipts;
        this.orders = orders;
        this.suppliers = suppliers;
        this.catalog = catalog;
        this.stock = stock;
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
    PageView<ReceiptSummary> list(long locationId, GoodsReceiptStatus status, Long supplierId, int page, int size) {
        var found = receipts.search(locationId, status, supplierId, PageRequest.of(Math.max(page, 0),
                Math.clamp(size, 1, 100), Sort.by(Sort.Direction.DESC, "id")));
        Map<Long, String> names = new HashMap<>();
        suppliers.findAllById(found.getContent().stream().map(GoodsReceipt::getSupplierId).distinct().toList())
                .forEach(s -> names.put(s.getId(), s.getName()));
        return new PageView<>(found.map(g -> new ReceiptSummary(g.getId(), g.getDocNo(), g.getStatus(), g.getSupplierId(),
                names.get(g.getSupplierId()), g.getSupplierInvoiceNo(), g.getSupplierInvoiceDate(), g.getReceivedDate(),
                g.getTotalAmount(), g.getCreatedBy(), g.getCreatedAt(), g.getVersion())).getContent(),
                found.getNumber(), found.getSize(), found.getTotalElements());
    }

    @Transactional(readOnly = true)
    ReceiptView get(long locationId, long id) {
        return view(receipts.findById(id).filter(g -> g.getLocationId() == locationId).orElseThrow(this::notFound));
    }

    // ---- changes ----

    ReceiptView create(long locationId, CreateReceiptRequest r) {
        ScopeTarget target = target(locationId);
        Header header = new Header(r.supplierId(), r.purchaseOrderId(), invoiceNo(r.supplierInvoiceNo()),
                r.supplierInvoiceDate());
        PurchaseOrder po = header.purchaseOrderId() == null ? null : orders.findById(header.purchaseOrderId()).orElse(null);
        List<GoodsReceiptLine.Data> lines = validate(locationId, -1, header, po, r.lines());
        GoodsReceipt grn = new GoodsReceipt(target.companyId(), locationId);
        grn.setHeader(header.supplierId(), header.purchaseOrderId(), header.invoiceNo(), header.invoiceDate(), clean(r.note()));
        for (int i = 0; i < lines.size(); i++) grn.addLine(i + 1, lines.get(i));
        saveChecked(grn, header);
        record(AuditAction.GOODS_RECEIPT_CREATED, grn);
        return view(grn);
    }

    ReceiptView update(long locationId, long id, UpdateReceiptRequest r) {
        GoodsReceipt grn = lockForChange(locationId, id, r.version());
        if (grn.getStatus() != DRAFT) throw state(grn, "EDIT");
        Header header = new Header(r.supplierId(), r.purchaseOrderId(), invoiceNo(r.supplierInvoiceNo()),
                r.supplierInvoiceDate());
        PurchaseOrder po = header.purchaseOrderId() == null ? null : orders.findById(header.purchaseOrderId()).orElse(null);
        List<GoodsReceiptLine.Data> lines = validate(locationId, id, header, po, r.lines());
        grn.setHeader(header.supplierId(), header.purchaseOrderId(), header.invoiceNo(), header.invoiceDate(), clean(r.note()));
        grn.getLines().clear();
        receipts.flush();                                  // deletes before inserts: (receipt, line_no) is unique
        for (int i = 0; i < lines.size(); i++) grn.addLine(i + 1, lines.get(i));
        saveChecked(grn, header);
        record(AuditAction.GOODS_RECEIPT_UPDATED, grn);
        return view(grn);
    }

    /** All or nothing: PO lock → re-check → number → stock in (product order) → PO progress → totals. */
    ReceiptView post(long locationId, long id, Long version) {
        GoodsReceipt grn = lockForChange(locationId, id, version);
        if (grn.getStatus() != DRAFT) throw state(grn, POSTED.name());
        PurchaseOrder po = grn.getPurchaseOrderId() == null ? null
                : orders.lockById(grn.getPurchaseOrderId()).orElse(null);
        Header header = new Header(grn.getSupplierId(), grn.getPurchaseOrderId(), grn.getSupplierInvoiceNo(),
                grn.getSupplierInvoiceDate());
        validate(locationId, id, header, po, requests(grn));

        BigDecimal vatRate = vatRate();
        LocalDate today = today();
        ScopeTarget t = target(locationId);
        String docNo = numbers.next(t.companyId(), t.branchId(), DocType.PURCHASE_RECEIPT, calendar.toBs(today)).value();

        Map<Long, PurchaseOrderLine> poLines = new HashMap<>();
        if (po != null) po.getLines().forEach(l -> poLines.put(l.getId(), l));
        List<GoodsReceiptLine> inOrder = new ArrayList<>(grn.getLines());
        inOrder.sort(Comparator.comparingLong(GoodsReceiptLine::getProductId).thenComparingInt(GoodsReceiptLine::getLineNo));

        Totals totals = Totals.ZERO;
        for (GoodsReceiptLine line : inOrder) {
            LineAmounts a = PurchaseLineMath.amounts(line.mathInput(vatRate));
            BigDecimal mrpPerBase = line.getMrp() == null ? null
                    : line.getMrp().divide(line.getPackSize(), 4, RoundingMode.HALF_UP);
            Result result = receiveLine(locationId, grn, line, docNo, a, mrpPerBase);
            line.posted(a, result.batchId());
            totals = totals.plus(a);
            if (line.getPurchaseOrderLineId() != null) {
                poLines.get(line.getPurchaseOrderLineId()).addReceived(line.getQty().add(line.getFreeQty()));
            }
        }
        if (po != null) {
            po.markReceived(po.getLines().stream().allMatch(l -> l.getReceivedQty().compareTo(l.ordered()) >= 0));
        }
        grn.post(docNo, today, vatRate, totals, currentUser(), Instant.now(clock));
        receipts.flush();
        record(AuditAction.GOODS_RECEIPT_POSTED, grn);
        return view(grn);
    }

    ReceiptView cancel(long locationId, long id, Long version) {
        GoodsReceipt grn = lockForChange(locationId, id, version);
        if (grn.getStatus() != DRAFT) throw state(grn, CANCELLED.name());
        grn.cancel(currentUser(), Instant.now(clock));
        receipts.flush();
        record(AuditAction.GOODS_RECEIPT_CANCELLED, grn);
        return view(grn);
    }

    /** Inventory's rule failures (batch no., expiry, MRP mismatch …) come back with this line's number. */
    private Result receiveLine(long locationId, GoodsReceipt grn, GoodsReceiptLine line, String docNo, LineAmounts a,
                               BigDecimal mrpPerBase) {
        try {
            return stock.receive(new Receive(locationId, line.getProductId(), line.getBatchNo(), line.getMfgDate(),
                    line.getExpiryDate(), a.receivedBaseQty(), MovementType.RECEIPT,
                    new DocRef(DOC_TYPE, grn.getId(), line.getId()), "GRN " + docNo), new Valuation(a.unitCost(), mrpPerBase));
        } catch (BusinessException e) {
            if (e.errorCode() != InventoryErrors.INVENTORY_RULES_VIOLATED) throw e;
            List<Violation> found = new ArrayList<>();
            if (e.details().get("violations") instanceof List<?> codes) {
                codes.forEach(code -> found.add(new Violation(line.getLineNo(), String.valueOf(code))));
            }
            throw violations(found);
        }
    }

    // ---- validation ----

    private List<GoodsReceiptLine.Data> validate(long locationId, long receiptId, Header h, PurchaseOrder po,
                                                 List<ReceiptLineRequest> lines) {
        List<Violation> found = new ArrayList<>();
        LocalDate today = today();
        if (h.supplierId() == null) found.add(new Violation(0, SUPPLIER_REQUIRED));
        else {
            Optional<Supplier> supplier = suppliers.findById(h.supplierId());
            if (supplier.isEmpty()) found.add(new Violation(0, SUPPLIER_UNKNOWN));
            else if (!supplier.get().isActive()) found.add(new Violation(0, SUPPLIER_INACTIVE));
        }
        if (h.invoiceNo() == null) found.add(new Violation(0, INVOICE_NO_REQUIRED));
        else if (h.invoiceNo().length() > 50) found.add(new Violation(0, INVOICE_NO_TOO_LONG));
        if (h.invoiceDate() == null) found.add(new Violation(0, INVOICE_DATE_REQUIRED));
        else if (h.invoiceDate().isAfter(today)) found.add(new Violation(0, INVOICE_DATE_IN_FUTURE));
        if (h.purchaseOrderId() != null) {
            if (po == null || po.getLocationId() != locationId) found.add(new Violation(0, PO_UNKNOWN));
            else {
                if (!Objects.equals(po.getSupplierId(), h.supplierId())) found.add(new Violation(0, PO_OTHER_SUPPLIER));
                if (po.getStatus() != PurchaseOrderStatus.ORDERED && po.getStatus() != PurchaseOrderStatus.PARTIAL) {
                    found.add(new Violation(0, PO_NOT_OPEN));
                }
            }
        }
        if (lines == null || lines.isEmpty()) found.add(new Violation(0, NO_LINES));
        else if (lines.size() > MAX_LINES) found.add(new Violation(0, TOO_MANY_LINES));

        Map<Long, PurchaseOrderLine> poLines = new HashMap<>();
        if (po != null && po.getLocationId() == locationId) po.getLines().forEach(l -> poLines.put(l.getId(), l));
        Map<Long, BigDecimal> receiving = new HashMap<>();
        Map<Long, Integer> firstLineOf = new HashMap<>();
        Set<String> seen = new HashSet<>();
        BigDecimal vatRate = vatRate();
        List<GoodsReceiptLine.Data> data = new ArrayList<>();

        for (int i = 0; lines != null && i < lines.size() && i < MAX_LINES; i++) {
            int n = i + 1;
            ReceiptLineRequest l = lines.get(i);
            if (l.productId() == null) { found.add(new Violation(n, PRODUCT_REQUIRED)); continue; }
            if (l.packUnitId() == null) { found.add(new Violation(n, PACK_REQUIRED)); continue; }
            Optional<PackFacts> pack = catalog.pack(l.productId(), l.packUnitId());
            if (pack.isEmpty()) { found.add(new Violation(n, PACK_NOT_FOR_PRODUCT)); continue; }
            PackFacts p = pack.get();
            if (!p.productActive()) found.add(new Violation(n, PRODUCT_INACTIVE));
            if (!p.purchasable() || !p.packActive()) found.add(new Violation(n, PACK_NOT_PURCHASABLE));

            BigDecimal free = l.freeQty() == null ? BigDecimal.ZERO : l.freeQty();
            BigDecimal discount = l.discountPercent() == null ? BigDecimal.ZERO : l.discountPercent();
            boolean vatable = p.vatCategory() == VatCategory.STANDARD;
            var math = new PurchaseLineMath.LineInput(l.qty(), free, p.packSize(), l.rate(), discount, vatable, vatRate);
            List<String> mathProblems = PurchaseLineMath.violations(math);
            mathProblems.forEach(code -> found.add(new Violation(n, code)));
            if (mathProblems.isEmpty()
                    && l.qty().add(free).multiply(p.packSize()).stripTrailingZeros().scale() > 3) {
                found.add(new Violation(n, QTY_INVALID_FOR_PACK));      // base units must fit Qty (3 decimals)
            }
            if (l.mrp() != null && l.mrp().signum() < 0) found.add(new Violation(n, MRP_INVALID));
            if (l.expiryDate() != null && l.expiryDate().isBefore(today)) found.add(new Violation(n, EXPIRED_ON_RECEIPT));
            String batchKey = p.packId() + "|" + (l.batchNo() == null ? "" : l.batchNo().strip().toUpperCase(Locale.ROOT));
            if (!seen.add(batchKey)) found.add(new Violation(n, DUPLICATE_LINE));

            if (l.purchaseOrderLineId() != null) {
                PurchaseOrderLine pl = poLines.get(l.purchaseOrderLineId());
                if (h.purchaseOrderId() == null) found.add(new Violation(n, PO_LINE_WITHOUT_ORDER));
                else if (pl == null) found.add(new Violation(n, PO_LINE_UNKNOWN));
                else if (pl.getProductId() != p.productId() || pl.getPackUnitId() != p.packId()) {
                    found.add(new Violation(n, PO_LINE_MISMATCH));
                } else if (l.qty() != null) {
                    receiving.merge(pl.getId(), l.qty().add(free), BigDecimal::add);
                    firstLineOf.putIfAbsent(pl.getId(), n);
                }
            }
            data.add(new GoodsReceiptLine.Data(l.purchaseOrderLineId(), p.productId(), p.packId(), p.packName(),
                    p.packSize(), vatable, l.batchNo() == null || l.batchNo().isBlank() ? null : l.batchNo().strip(),
                    l.mfgDate(), l.expiryDate(), l.mrp(), l.qty(), free, l.rate(), discount));
        }
        // no more than ordered (paid + free), counting what earlier receipts brought
        receiving.forEach((poLineId, packs) -> {
            PurchaseOrderLine pl = poLines.get(poLineId);
            if (pl.getReceivedQty().add(packs).compareTo(pl.ordered()) > 0) {
                found.add(new Violation(firstLineOf.get(poLineId), OVER_RECEIPT));
            }
        });
        if (!found.isEmpty()) throw violations(found);
        if (h.supplierId() != null && receipts.invoiceTaken(h.supplierId(), h.invoiceNo(), receiptId)) {
            throw duplicateInvoice(h.invoiceNo());
        }
        return data;
    }

    private static List<ReceiptLineRequest> requests(GoodsReceipt g) {
        return g.getLines().stream().map(l -> new ReceiptLineRequest(l.getPurchaseOrderLineId(), l.getProductId(),
                l.getPackUnitId(), l.getBatchNo(), l.getMfgDate(), l.getExpiryDate(), l.getMrp(), l.getQty(),
                l.getFreeQty(), l.getRate(), l.getDiscountPercent())).toList();
    }

    /** "inv 001 " → "INV 001": the uniqueness rule compares what people mean, not how they typed it. */
    static String invoiceNo(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return raw.strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** The filtered unique index decides a race between two clerks entering the same bill. */
    private void saveChecked(GoodsReceipt grn, Header h) {
        try {
            receipts.saveAndFlush(grn);
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("uq_goods_receipt_supplier_invoice")) {
                throw duplicateInvoice(h.invoiceNo());
            }
            throw e;
        }
    }

    private GoodsReceipt lockForChange(long locationId, long id, Long version) {
        GoodsReceipt grn = receipts.lockById(id).filter(g -> g.getLocationId() == locationId).orElseThrow(this::notFound);
        if (version == null || grn.getVersion() != version + 1) {   // FORCE_INCREMENT bumps as it locks
            throw new ObjectOptimisticLockingFailureException(GoodsReceipt.class, id);
        }
        em.lock(grn, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        return grn;
    }

    private ScopeTarget target(long locationId) {
        return hierarchy.targetOf(AccessScope.location(locationId)).orElseThrow(this::notFound);
    }

    // ---- views ----

    private ReceiptView view(GoodsReceipt g) {
        boolean posted = g.getStatus() == POSTED;
        BigDecimal vatRate = posted ? g.getVatRate() : vatRate();
        Map<Long, String[]> products = productNames(g.getLines().stream().map(GoodsReceiptLine::getProductId).toList());
        Totals totals = Totals.ZERO;
        List<ReceiptLineView> lines = new ArrayList<>();
        for (GoodsReceiptLine l : g.getLines()) {
            Amounts amounts;
            BigDecimal baseQty = l.getReceivedBaseQty();
            BigDecimal unitCost = l.getUnitCost();
            if (posted) {
                amounts = new Amounts(l.getGrossAmount(), l.getDiscountAmount(), l.getNetAmount(), l.getVatAmount(),
                        l.getTotalAmount());
            } else {
                LineAmounts a = PurchaseLineMath.amounts(l.mathInput(vatRate));
                totals = totals.plus(a);
                amounts = new Amounts(a.gross(), a.discount(), a.net(), a.vat(), a.total());
                baseQty = a.receivedBaseQty().value();
                unitCost = a.unitCost();
            }
            String[] p = products.getOrDefault(l.getProductId(), new String[] {null, null});
            lines.add(new ReceiptLineView(l.getId(), l.getLineNo(), l.getPurchaseOrderLineId(), l.getProductId(), p[0], p[1],
                    l.getPackUnitId(), l.getPackName(), l.getPackSize(), l.isVatable(), l.getBatchNo(), l.getMfgDate(),
                    l.getExpiryDate(), l.getMrp(), l.getQty(), l.getFreeQty(), l.getRate(), l.getDiscountPercent(),
                    baseQty, unitCost, l.getBatchId(), amounts));
        }
        Amounts header = posted
                ? new Amounts(g.getGrossAmount(), g.getDiscountAmount(), g.getNetAmount(), g.getVatAmount(), g.getTotalAmount())
                : new Amounts(totals.gross(), totals.discount(), totals.net(), totals.vat(), totals.total());
        Supplier s = suppliers.findById(g.getSupplierId()).orElse(null);
        String poNo = g.getPurchaseOrderId() == null ? null
                : orders.findById(g.getPurchaseOrderId()).map(PurchaseOrder::getDocNo).orElse(null);
        return new ReceiptView(g.getId(), g.getDocNo(), g.getStatus(), g.getLocationId(), g.getSupplierId(),
                s == null ? null : s.getName(), s == null ? null : s.getPanVatNo(), g.getPurchaseOrderId(), poNo,
                g.getSupplierInvoiceNo(), g.getSupplierInvoiceDate(), g.getReceivedDate(), vatRate, g.getNote(),
                g.getCreatedBy(), g.getCreatedAt(), g.getPostedBy(), g.getPostedAt(), g.getVersion(), lines, header);
    }

    private Map<Long, String[]> productNames(Collection<Long> ids) {
        Map<Long, String[]> names = new HashMap<>();
        if (ids.isEmpty()) return names;
        jdbc.query("SELECT id, code, name FROM dbo.product WHERE id IN (:ids)", Map.of("ids", new HashSet<>(ids)),
                rs -> { names.put(rs.getLong("id"), new String[] {rs.getString("code"), rs.getString("name")}); });
        return names;
    }

    // ---- helpers ----

    private BigDecimal vatRate() {
        return BigDecimal.valueOf(settings.intValue(SettingKey.TAX_VAT_RATE_PERCENT));
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(PurchaseOrderService.NEPAL));
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static String currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p) return p.getUsername();
        throw new IllegalStateException("Goods receipts need a signed-in user");
    }

    private void record(AuditAction action, GoodsReceipt g) {
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", g.getStatus().name());
        after.put("docNo", g.getDocNo());
        after.put("supplierId", g.getSupplierId());
        after.put("supplierInvoiceNo", g.getSupplierInvoiceNo());
        after.put("purchaseOrderId", g.getPurchaseOrderId());
        after.put("total", g.getTotalAmount());
        audit.record(AuditEvent.of(action).entity(ENTITY, g.getId()).after(after));
    }

    private BusinessException notFound() {
        return new BusinessException(ProcurementErrors.GOODS_RECEIPT_NOT_FOUND, "No such goods receipt here.", Map.of());
    }

    private static BusinessException state(GoodsReceipt g, String target) {
        return new BusinessException(ProcurementErrors.GOODS_RECEIPT_STATE, "A " + g.getStatus() + " receipt can't do that.",
                Map.of("status", g.getStatus().name(), "target", target));
    }

    private static BusinessException duplicateInvoice(String invoiceNo) {
        return new BusinessException(ProcurementErrors.DUPLICATE_SUPPLIER_INVOICE,
                "This supplier's invoice is already entered.", Map.of("supplierInvoiceNo", invoiceNo));
    }

    private static BusinessException violations(List<Violation> found) {
        return new BusinessException(ProcurementErrors.PROCUREMENT_RULES_VIOLATED, "The goods receipt breaks the rules.",
                Map.of("violations", found.stream().map(Violation::code).distinct().toList(),
                        "lines", found.stream().map(v -> Map.of("line", v.line(), "code", v.code())).toList()));
    }
}