package np.pharmaplus.procurement.internal;

import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.procurement.api.SupplierReturnDtos.*;
import np.pharmaplus.procurement.api.SupplierReturnErrors;
import np.pharmaplus.procurement.api.SupplierReturnStatus;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.numbering.DocType;
import np.pharmaplus.shared.numbering.DocumentNumbers;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** ADR-024 R9–R11: draft → post (by someone else) → stock out at the receipt line's cost. */
@Service
@Transactional
class SupplierReturnService {

    static final ZoneId NEPAL = ZoneId.of("Asia/Kathmandu");
    static final String DOC_TYPE = "PURCHASE_RETURN";
    static final int MAX_LINES = 100;

    static final String RECEIPT_REQUIRED = "RECEIPT_REQUIRED";
    static final String RECEIPT_NOT_POSTED = "RECEIPT_NOT_POSTED";
    static final String REASON_REQUIRED = "REASON_REQUIRED";
    static final String NO_LINES = "NO_LINES";
    static final String TOO_MANY_LINES = "TOO_MANY_LINES";
    static final String LINE_NOT_ON_RECEIPT = "LINE_NOT_ON_RECEIPT";
    static final String DUPLICATE_LINE = "DUPLICATE_LINE";
    static final String QTY_INVALID = "QTY_INVALID";
    static final String QTY_EXCEEDS_RETURNABLE = "QTY_EXCEEDS_RETURNABLE";
    static final String LOCATION_INVALID = "LOCATION_INVALID";
    static final String NOT_DRAFT = "NOT_DRAFT";
    static final String POSTER_IS_DRAFTER = "POSTER_IS_DRAFTER";

    record Problem(int line, String code) {}
    record Shortage(int line, BigDecimal available) {}
    record Receipt(long id, String docNo, String status, long locationId, long supplierId, String supplierName) {}
    record ReceiptLine(long id, int lineNo, long productId, String productName, String packName, BigDecimal packSize,
                       long batchId, String batchNo, LocalDate expiry, BigDecimal receivedBase, BigDecimal unitCost,
                       BigDecimal returnedBase) {}

    private final SupplierReturnRepository returns;
    private final StockService stock;
    private final DocumentNumbers numbers;
    private final BsCalendar calendar;
    private final AuditLog audit;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    SupplierReturnService(SupplierReturnRepository returns, StockService stock, DocumentNumbers numbers, BsCalendar calendar,
                          AuditLog audit, JdbcTemplate jdbc, Clock clock) {
        this.returns = returns;
        this.stock = stock;
        this.numbers = numbers;
        this.calendar = calendar;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    // ---- reads ----

    @Transactional(readOnly = true)
    public ReturnableReceiptView returnable(long locationId, long receiptId) {
        Receipt rc = receipt(locationId, receiptId);
        Long quarantine = quarantineOf(locationId);
        List<ReturnableReceiptLine> lines = receiptLines(rc.id()).values().stream().map(l -> {
            BigDecimal received = l.receivedBase() == null ? BigDecimal.ZERO : l.receivedBase();
            return new ReturnableReceiptLine(l.id(), l.lineNo(), l.productId(), l.productName(), l.packName(), l.packSize(),
                    l.batchId(), l.batchNo(), l.expiry(), packs(received, l.packSize()), packs(l.returnedBase(), l.packSize()),
                    packs(received.subtract(l.returnedBase()), l.packSize()), l.unitCost(),
                    packs(onHand(locationId, l.batchId()), l.packSize()),
                    quarantine == null ? BigDecimal.ZERO : packs(onHand(quarantine, l.batchId()), l.packSize()));
        }).toList();
        return new ReturnableReceiptView(rc.id(), rc.docNo(), rc.supplierId(), rc.supplierName(), quarantine, lines);
    }

    @Transactional(readOnly = true)
    public SupplierReturnView get(long locationId, long id) {
        return view(here(locationId, id));
    }

    @Transactional(readOnly = true)
    public SupplierReturnPage list(long locationId, SupplierReturnStatus status, int page, int size) {
        int p = Math.max(page, 0);
        int s = Math.clamp(size, 1, 100);
        String filter = status == null ? "" : " AND sr.status = '" + status.name() + "'";        // enum, not user text
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM dbo.supplier_return sr WHERE sr.location_id = ?" + filter,
                Long.class, locationId);
        List<SupplierReturnSummary> items = jdbc.query("""
                SELECT sr.id, sr.doc_no, sr.status, s.name AS supplier_name, gr.doc_no AS receipt_no, sr.total_amount,
                       sr.created_by, sr.created_at
                FROM dbo.supplier_return sr
                JOIN dbo.supplier s ON s.id = sr.supplier_id
                JOIN dbo.goods_receipt gr ON gr.id = sr.goods_receipt_id
                WHERE sr.location_id = ?""" + filter + """
                 ORDER BY sr.id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY""",
                (rs, i) -> new SupplierReturnSummary(rs.getLong("id"), rs.getString("doc_no"),
                        SupplierReturnStatus.valueOf(rs.getString("status")), rs.getString("supplier_name"),
                        rs.getString("receipt_no"), rs.getBigDecimal("total_amount"), rs.getString("created_by"),
                        rs.getTimestamp("created_at").toLocalDateTime().toInstant(java.time.ZoneOffset.UTC)),
                locationId, (long) p * s, s);
        return new SupplierReturnPage(items, p, s, total == null ? 0 : total);
    }

    // ---- drafts ----

    public SupplierReturnView create(long locationId, CreateSupplierReturnRequest r) {
        if (r.goodsReceiptId() == null) throw rejected(List.of(new Problem(0, RECEIPT_REQUIRED)), List.of());
        Receipt rc = receipt(locationId, r.goodsReceiptId());
        long[] org = companyAndBranch(locationId);
        SupplierReturn sr = new SupplierReturn(org[0], org[1], locationId, rc.id(), rc.supplierId(), clean(r.reason()));
        fill(sr, rc, locationId, r.reason(), r.lines());
        return view(returns.saveAndFlush(sr));
    }

    public SupplierReturnView update(long locationId, long id, UpdateSupplierReturnRequest r) {
        SupplierReturn sr = lockHere(locationId, id, r.version());
        requireDraft(sr);
        Receipt rc = receipt(locationId, sr.getGoodsReceiptId());
        sr.clearLines();
        returns.flush();                                                    // two-phase replace: delete, then insert
        sr.setReason(clean(r.reason()));
        fill(sr, rc, locationId, r.reason(), r.lines());
        return view(returns.saveAndFlush(sr));
    }

    public SupplierReturnView cancel(long locationId, long id, long version) {
        SupplierReturn sr = lockHere(locationId, id, version);
        requireDraft(sr);
        sr.cancel();
        audit.record(AuditEvent.of(AuditAction.SUPPLIER_RETURN_CANCELLED).entity("SupplierReturn", sr.getId())
                .after(Map.of("receipt", sr.getGoodsReceiptId())));
        return view(returns.saveAndFlush(sr));
    }

    // ---- post (R10) ----

    public SupplierReturnView post(long locationId, long id, long version) {
        SupplierReturn sr = lockHere(locationId, id, version);
        requireDraft(sr);
        String me = username();
        if (me.equalsIgnoreCase(sr.getCreatedBy()) || me.equalsIgnoreCase(sr.getUpdatedBy())) {
            throw rejected(List.of(new Problem(0, POSTER_IS_DRAFTER)), List.of());
        }
        Receipt rc = receipt(locationId, sr.getGoodsReceiptId());
        Map<Long, ReceiptLine> lines = receiptLines(rc.id());              // re-check: other returns may have posted since
        List<Problem> problems = new ArrayList<>();
        List<Shortage> shortages = new ArrayList<>();
        for (SupplierReturnLine l : sr.getLines()) {
            ReceiptLine rl = lines.get(l.getGoodsReceiptLineId());
            BigDecimal left = rl.receivedBase().subtract(rl.returnedBase());
            if (l.getBaseQty().compareTo(left) > 0) {
                problems.add(new Problem(l.getLineNo(), QTY_EXCEEDS_RETURNABLE));
                shortages.add(new Shortage(l.getLineNo(), packs(left, rl.packSize())));
            }
        }
        if (!problems.isEmpty()) throw rejected(problems, shortages);

        stock.lockProducts(sr.getLines().stream().map(l -> lines.get(l.getGoodsReceiptLineId()).productId()).toList());
        LocalDate today = LocalDate.now(clock.withZone(NEPAL));
        String docNo = numbers.next(sr.getCompanyId(), sr.getBranchId(), DocType.PURCHASE_RETURN, calendar.toBs(today)).value();
        for (SupplierReturnLine l : sr.getLines()) {                       // INSUFFICIENT_STOCK from inventory rolls back all
            stock.issue(new Issue(l.getFromLocationId(), l.getBatchId(), new Qty(l.getBaseQty().stripTrailingZeros()),
                    MovementType.SUPPLIER_RETURN, new DocRef(DOC_TYPE, sr.getId(), l.getId()), "PR " + docNo));
        }
        BigDecimal total = sr.getLines().stream().map(SupplierReturnLine::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        sr.post(docNo, today, me, Instant.now(clock), total);
        audit.record(AuditEvent.of(AuditAction.SUPPLIER_RETURN_POSTED).entity("SupplierReturn", sr.getId())
                .after(Map.of("docNo", docNo, "receipt", rc.docNo(), "total", total, "drafter", sr.getCreatedBy())));
        return view(returns.saveAndFlush(sr));
    }

    // ---- building a draft ----

    private void fill(SupplierReturn sr, Receipt rc, long locationId, String reason, List<SupplierReturnLineRequest> req) {
        List<Problem> problems = new ArrayList<>();
        List<Shortage> shortages = new ArrayList<>();
        if (!"POSTED".equals(rc.status())) problems.add(new Problem(0, RECEIPT_NOT_POSTED));
        if (clean(reason) == null) problems.add(new Problem(0, REASON_REQUIRED));
        List<SupplierReturnLineRequest> lines = req == null ? List.of() : req;
        if (lines.isEmpty()) problems.add(new Problem(0, NO_LINES));
        if (lines.size() > MAX_LINES) problems.add(new Problem(0, TOO_MANY_LINES));
        Map<Long, ReceiptLine> received = receiptLines(rc.id());
        Set<Long> allowedFrom = new HashSet<>(List.of(locationId));
        Long quarantine = quarantineOf(locationId);
        if (quarantine != null) allowedFrom.add(quarantine);
        Set<Long> seen = new HashSet<>();
        List<SupplierReturnLine.Data> data = new ArrayList<>();
        for (int i = 0; i < Math.min(lines.size(), MAX_LINES); i++) {
            int n = i + 1;
            SupplierReturnLineRequest l = lines.get(i);
            ReceiptLine rl = l.goodsReceiptLineId() == null ? null : received.get(l.goodsReceiptLineId());
            if (rl == null) { problems.add(new Problem(n, LINE_NOT_ON_RECEIPT)); continue; }
            if (!seen.add(rl.id())) { problems.add(new Problem(n, DUPLICATE_LINE)); continue; }
            long from = l.fromLocationId() == null ? locationId : l.fromLocationId();
            if (!allowedFrom.contains(from)) { problems.add(new Problem(n, LOCATION_INVALID)); continue; }
            BigDecimal base = l.qty() == null ? null : l.qty().multiply(rl.packSize()).stripTrailingZeros();
            if (base == null || base.signum() <= 0 || base.scale() > 3) { problems.add(new Problem(n, QTY_INVALID)); continue; }
            BigDecimal left = (rl.receivedBase() == null ? BigDecimal.ZERO : rl.receivedBase()).subtract(rl.returnedBase());
            if (base.compareTo(left) > 0) {
                problems.add(new Problem(n, QTY_EXCEEDS_RETURNABLE));
                shortages.add(new Shortage(n, packs(left, rl.packSize())));
                continue;
            }
            BigDecimal amount = rl.unitCost() == null ? null : rl.unitCost().multiply(base).setScale(2, RoundingMode.HALF_UP);
            data.add(new SupplierReturnLine.Data(rl.id(), rl.batchId(), from, l.qty(), base, rl.unitCost(), amount));
        }
        if (!problems.isEmpty()) throw rejected(problems, shortages);
        data.forEach(sr::addLine);
    }

    // ---- queries ----

    private Receipt receipt(long locationId, long id) {
        return jdbc.query("""
                SELECT gr.id, gr.doc_no, gr.status, gr.location_id, gr.supplier_id, s.name AS supplier_name
                FROM dbo.goods_receipt gr JOIN dbo.supplier s ON s.id = gr.supplier_id
                WHERE gr.id = ? AND gr.location_id = ?""", (rs, i) -> new Receipt(rs.getLong("id"), rs.getString("doc_no"),
                rs.getString("status"), rs.getLong("location_id"), rs.getLong("supplier_id"), rs.getString("supplier_name")),
                id, locationId).stream().findFirst().orElseThrow(() -> new BusinessException(
                SupplierReturnErrors.SUPPLIER_RETURN_RULES_VIOLATED, "No such goods receipt here.",
                Map.of("violations", List.of(RECEIPT_REQUIRED), "lines", List.of(Map.of("line", 0, "code", RECEIPT_REQUIRED)),
                        "shortages", List.of())));
    }

    /** Each posted receipt line with what POSTED supplier returns have already taken back from it. */
    private Map<Long, ReceiptLine> receiptLines(long receiptId) {
        Map<Long, ReceiptLine> out = new LinkedHashMap<>();
        jdbc.query("""
                SELECT grl.id, grl.line_no, grl.product_id, p.name AS product_name, grl.pack_name, grl.pack_size,
                       grl.batch_id, b.batch_no, b.expiry_date, grl.received_base_qty, grl.unit_cost,
                       COALESCE(r.base, 0) AS returned_base
                FROM dbo.goods_receipt_line grl
                JOIN dbo.product p ON p.id = grl.product_id
                JOIN dbo.batch b ON b.id = grl.batch_id
                LEFT JOIN (SELECT srl.goods_receipt_line_id, SUM(srl.base_qty) AS base
                           FROM dbo.supplier_return_line srl JOIN dbo.supplier_return sr ON sr.id = srl.supplier_return_id
                           WHERE sr.status = 'POSTED' GROUP BY srl.goods_receipt_line_id) r ON r.goods_receipt_line_id = grl.id
                WHERE grl.goods_receipt_id = ? AND grl.batch_id IS NOT NULL
                ORDER BY grl.line_no""", rs -> {
            Date expiry = rs.getDate("expiry_date");
            out.put(rs.getLong("id"), new ReceiptLine(rs.getLong("id"), rs.getInt("line_no"), rs.getLong("product_id"),
                    rs.getString("product_name"), rs.getString("pack_name"), rs.getBigDecimal("pack_size"), rs.getLong("batch_id"),
                    rs.getString("batch_no"), expiry == null ? null : expiry.toLocalDate(), rs.getBigDecimal("received_base_qty"),
                    rs.getBigDecimal("unit_cost"), rs.getBigDecimal("returned_base")));
        }, receiptId);
        return out;
    }

    private Long quarantineOf(long locationId) {
        return jdbc.query("""
                SELECT TOP (1) q.id FROM dbo.location q JOIN dbo.location s ON s.branch_id = q.branch_id
                WHERE s.id = ? AND q.location_type = 'QUARANTINE' AND q.is_active = 1 ORDER BY q.id""",
                (rs, i) -> rs.getLong("id"), locationId).stream().findFirst().orElse(null);
    }

    private long[] companyAndBranch(long locationId) {
        return jdbc.queryForObject("SELECT b.company_id, l.branch_id FROM dbo.location l JOIN dbo.branch b ON b.id = l.branch_id WHERE l.id = ?",
                (rs, i) -> new long[] {rs.getLong("company_id"), rs.getLong("branch_id")}, locationId);
    }

    private BigDecimal onHand(long locationId, long batchId) {
        BigDecimal v = jdbc.query("SELECT qty_on_hand FROM dbo.stock_balance WHERE location_id = ? AND batch_id = ?",
                (rs, i) -> rs.getBigDecimal(1), locationId, batchId).stream().findFirst().orElse(BigDecimal.ZERO);
        return v == null ? BigDecimal.ZERO : v;
    }

    // ---- helpers ----

    private SupplierReturn here(long locationId, long id) {
        return returns.findById(id).filter(r -> r.getLocationId() == locationId).orElseThrow(() ->
                new BusinessException(SupplierReturnErrors.SUPPLIER_RETURN_NOT_FOUND, "No such supplier return here.", Map.of()));
    }

    private SupplierReturn lockHere(long locationId, long id, Long version) {
        SupplierReturn sr = returns.lockById(id).filter(r -> r.getLocationId() == locationId).orElseThrow(() ->
                new BusinessException(SupplierReturnErrors.SUPPLIER_RETURN_NOT_FOUND, "No such supplier return here.", Map.of()));
        // PESSIMISTIC_FORCE_INCREMENT bumps the version as it locks, so the caller holds the one before it
        if (version == null || sr.getVersion() != version + 1) {
            throw new ObjectOptimisticLockingFailureException(SupplierReturn.class, id);
        }
        return sr;
    }

    private static void requireDraft(SupplierReturn sr) {
        if (sr.getStatus() != SupplierReturnStatus.DRAFT) throw rejected(List.of(new Problem(0, NOT_DRAFT)), List.of());
    }

    private static BigDecimal packs(BigDecimal base, BigDecimal packSize) {
        return base.divide(packSize, 4, RoundingMode.HALF_UP).stripTrailingZeros();
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String username() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p) return p.getUsername();
        throw new IllegalStateException("Supplier returns need a signed-in user");
    }

    private static BusinessException rejected(List<Problem> problems, List<Shortage> shortages) {
        return new BusinessException(SupplierReturnErrors.SUPPLIER_RETURN_RULES_VIOLATED, "The supplier return can't be saved.",
                Map.of("violations", problems.stream().map(Problem::code).distinct().toList(),
                        "lines", problems.stream().map(p -> Map.of("line", p.line(), "code", p.code())).toList(),
                        "shortages", shortages.stream().map(s -> Map.of("line", s.line(), "available", s.available())).toList()));
    }

    private SupplierReturnView view(SupplierReturn sr) {
        Map<Long, ReceiptLine> rl = receiptLines(sr.getGoodsReceiptId());
        Map<Long, String> locationNames = new HashMap<>();
        jdbc.query("SELECT id, name FROM dbo.location WHERE branch_id = ?", rs -> { locationNames.put(rs.getLong(1), rs.getString(2)); },
                sr.getBranchId());
        String[] head = jdbc.queryForObject("""
                SELECT gr.doc_no, s.name FROM dbo.goods_receipt gr JOIN dbo.supplier s ON s.id = gr.supplier_id WHERE gr.id = ?""",
                (rs, i) -> new String[] {rs.getString(1), rs.getString(2)}, sr.getGoodsReceiptId());
        List<SupplierReturnLineView> lines = sr.getLines().stream().map(l -> {
            ReceiptLine r = rl.get(l.getGoodsReceiptLineId());
            return new SupplierReturnLineView(l.getId(), l.getLineNo(), l.getGoodsReceiptLineId(), r.productId(), r.productName(),
                    r.packName(), r.batchNo(), r.expiry(), l.getQty(), l.getBaseQty(), l.getUnitCost(), l.getAmount(),
                    l.getFromLocationId(), locationNames.get(l.getFromLocationId()));
        }).toList();
        return new SupplierReturnView(sr.getId(), sr.getDocNo(), sr.getStatus(), sr.getLocationId(), sr.getGoodsReceiptId(),
                head[0], sr.getSupplierId(), head[1], sr.getReason(), sr.getTotalAmount(), sr.getReturnDate(),
                sr.getCreatedBy(), sr.getCreatedAt(), sr.getPostedBy(), sr.getPostedAt(), sr.getVersion(), lines);
    }
}