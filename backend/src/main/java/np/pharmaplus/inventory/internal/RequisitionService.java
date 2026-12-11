package np.pharmaplus.inventory.internal;

import np.pharmaplus.catalog.api.ProductCatalog;
import np.pharmaplus.inventory.api.FefoAllocator;
import np.pharmaplus.inventory.api.RequisitionDtos.*;
import np.pharmaplus.inventory.api.RequisitionStatus;
import np.pharmaplus.inventory.api.TransferDtos.CreateTransferRequest;
import np.pharmaplus.inventory.api.TransferDtos.TransferLineRequest;
import np.pharmaplus.inventory.api.TransferDtos.TransferView;
import np.pharmaplus.inventory.api.TransferErrors;
import np.pharmaplus.inventory.api.TransferStatus;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

/** ADR-025 T5: ask → fill (FEFO into a transfer draft) → status follows the transfers. */
@Service
@Transactional
class RequisitionService {

    static final int MAX_LINES = 100;
    static final String SUPPLIER_REQUIRED = "SUPPLIER_REQUIRED";
    static final String SUPPLIER_INVALID = "SUPPLIER_INVALID";
    static final String DIFFERENT_COMPANY = "DIFFERENT_COMPANY";
    static final String NO_LINES = "NO_LINES";
    static final String TOO_MANY_LINES = "TOO_MANY_LINES";
    static final String PACK_NOT_FOR_PRODUCT = "PACK_NOT_FOR_PRODUCT";
    static final String PRODUCT_INACTIVE = "PRODUCT_INACTIVE";
    static final String DUPLICATE_PRODUCT = "DUPLICATE_PRODUCT";
    static final String QTY_INVALID = "QTY_INVALID";
    static final String NOT_FILLABLE = "NOT_FILLABLE";
    static final String NOTHING_AVAILABLE = "NOTHING_AVAILABLE";
    static final String ALREADY_SENT = "ALREADY_SENT";

    record Problem(int line, String code) {}
    record Place(long id, String name, String type, long branchId, long companyId, boolean active) {}
    record Line(long id, int lineNo, long productId, BigDecimal baseQty, BigDecimal carried) {}

    private final StockRequisitionRepository requisitions;
    private final StockTransferService transfers;
    private final RequisitionStatusRefresher refresher;
    private final ProductCatalog catalog;
    private final FefoAllocator fefo;
    private final DocumentNumbers numbers;
    private final BsCalendar calendar;
    private final AuditLog audit;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    RequisitionService(StockRequisitionRepository requisitions, StockTransferService transfers, RequisitionStatusRefresher refresher,
                       ProductCatalog catalog, FefoAllocator fefo, DocumentNumbers numbers, BsCalendar calendar, AuditLog audit,
                       JdbcTemplate jdbc, Clock clock) {
        this.requisitions = requisitions;
        this.transfers = transfers;
        this.refresher = refresher;
        this.catalog = catalog;
        this.fefo = fefo;
        this.numbers = numbers;
        this.calendar = calendar;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    // ---- at the requesting location ----

    public RequisitionView create(long requestingLocationId, CreateRequisitionRequest r) {
        Place me = place(requestingLocationId).orElseThrow(this::notFound);
        List<Problem> problems = new ArrayList<>();
        Place from = r.supplyingLocationId() == null ? null : place(r.supplyingLocationId()).orElse(null);
        if (r.supplyingLocationId() == null) problems.add(new Problem(0, SUPPLIER_REQUIRED));
        else if (from == null || !from.active() || from.id() == me.id()
                || Set.of("IN_TRANSIT", "DISPOSAL", "QUARANTINE").contains(from.type())) problems.add(new Problem(0, SUPPLIER_INVALID));
        else if (from.companyId() != me.companyId()) problems.add(new Problem(0, DIFFERENT_COMPANY));

        List<RequisitionLineRequest> lines = r.lines() == null ? List.of() : r.lines();
        if (lines.isEmpty()) problems.add(new Problem(0, NO_LINES));
        if (lines.size() > MAX_LINES) problems.add(new Problem(0, TOO_MANY_LINES));
        Set<Long> products = new HashSet<>();
        List<Object[]> ok = new ArrayList<>();                               // productId, packId, qty, baseQty
        for (int i = 0; i < Math.min(lines.size(), MAX_LINES); i++) {
            int n = i + 1;
            RequisitionLineRequest l = lines.get(i);
            var pack = l.productId() == null || l.packUnitId() == null ? Optional.<ProductCatalog.PackFacts>empty()
                    : catalog.pack(l.productId(), l.packUnitId());
            if (pack.isEmpty()) { problems.add(new Problem(n, PACK_NOT_FOR_PRODUCT)); continue; }
            if (!pack.get().productActive() || !pack.get().packActive()) { problems.add(new Problem(n, PRODUCT_INACTIVE)); continue; }
            if (!products.add(l.productId())) { problems.add(new Problem(n, DUPLICATE_PRODUCT)); continue; }
            BigDecimal base = l.qty() == null ? null : l.qty().multiply(pack.get().packSize()).stripTrailingZeros();
            if (base == null || base.signum() <= 0 || base.scale() > 3) { problems.add(new Problem(n, QTY_INVALID)); continue; }
            ok.add(new Object[] {l.productId(), l.packUnitId(), l.qty(), base});
        }
        if (!problems.isEmpty()) throw rejected(problems);

        String docNo = numbers.next(me.companyId(), me.branchId(), DocType.STOCK_REQUISITION,
                calendar.toBs(LocalDate.now(clock.withZone(StockTransferService.NEPAL)))).value();
        StockRequisition req = new StockRequisition(docNo, me.companyId(), me.id(), from.id(), clean(r.note()));
        ok.forEach(x -> req.addLine((Long) x[0], (Long) x[1], (BigDecimal) x[2], (BigDecimal) x[3]));
        long id = requisitions.saveAndFlush(req).getId();
        audit.record(AuditEvent.of(AuditAction.STOCK_REQUISITION_CREATED).entity("StockRequisition", id)
                .after(Map.of("docNo", docNo, "lines", ok.size())));
        return view(id);
    }

    public RequisitionView cancel(long requestingLocationId, long id, long version) {
        StockRequisition req = lock(id, version);
        if (req.getRequestingLocationId() != requestingLocationId) throw notFound();
        if (lines(id).stream().anyMatch(l -> l.carried().signum() > 0) || req.getStatus() == RequisitionStatus.CANCELLED) {
            throw rejected(List.of(new Problem(0, ALREADY_SENT)));
        }
        jdbc.update("UPDATE dbo.stock_requisition SET status = 'CANCELLED', version = version + 1, updated_at = SYSUTCDATETIME() WHERE id = ?", id);
        audit.record(AuditEvent.of(AuditAction.STOCK_REQUISITION_CANCELLED).entity("StockRequisition", id).after(Map.of("docNo", req.getDocNo())));
        return view(id);
    }

    // ---- at the supplying location ----

    /** FEFO at the supplier for what is outstanding (capped per line if asked); creates one transfer draft. */
    public TransferView fill(long supplyingLocationId, long id, FillRequest r) {
        StockRequisition req = lock(id, r.version());
        if (req.getSupplyingLocationId() != supplyingLocationId) throw notFound();
        if (req.getStatus() == RequisitionStatus.FILLED || req.getStatus() == RequisitionStatus.CANCELLED) {
            throw rejected(List.of(new Problem(0, NOT_FILLABLE)));
        }
        Map<Long, BigDecimal> caps = new HashMap<>();
        (r.lines() == null ? List.<FillLineRequest>of() : r.lines()).forEach(x -> { if (x.lineId() != null) caps.put(x.lineId(), x.baseQty()); });

        List<TransferLineRequest> out = new ArrayList<>();
        Map<Long, Long> lineByBatch = new HashMap<>();
        for (Line l : lines(id)) {
            BigDecimal want = TransferMath.outstanding(l.baseQty(), l.carried());
            if (caps.containsKey(l.id())) want = want.min(caps.get(l.id()) == null ? BigDecimal.ZERO : caps.get(l.id()));
            if (!caps.isEmpty() && !caps.containsKey(l.id())) want = BigDecimal.ZERO;      // caps given: only those lines
            if (want.signum() <= 0) continue;
            FefoAllocator.Plan plan = fefo.plan(supplyingLocationId, l.productId(), new Qty(want.stripTrailingZeros()));
            for (FefoAllocator.Line part : plan.lines()) {                   // partial plans are fine (T5)
                out.add(new TransferLineRequest(part.batchId(), part.qty().value()));
                lineByBatch.put(part.batchId(), l.id());
            }
        }
        if (out.isEmpty()) throw rejected(List.of(new Problem(0, NOTHING_AVAILABLE)));

        TransferView draft = transfers.create(supplyingLocationId,
                new CreateTransferRequest(req.getRequestingLocationId(), "Requisition " + req.getDocNo(), out), id, lineByBatch);
        refresher.refresh(id);
        audit.record(AuditEvent.of(AuditAction.STOCK_REQUISITION_FILLED).entity("StockRequisition", id)
                .after(Map.of("docNo", req.getDocNo(), "transfer", draft.id(), "lines", out.size())));
        return draft;
    }

    // ---- reads (either end) ----

    @Transactional(readOnly = true)
    public RequisitionView get(long locationId, long id) {
        RequisitionView v = view(id);
        if (v.requestingLocationId() != locationId && v.supplyingLocationId() != locationId) throw notFound();
        return v;
    }

    /** direction: MINE (asked from here) or TO_SUPPLY (asked of here). */
    @Transactional(readOnly = true)
    public RequisitionPage list(long locationId, String direction, RequisitionStatus status, int page, int size) {
        int p = Math.max(page, 0);
        int s = Math.clamp(size, 1, 100);
        String side = "TO_SUPPLY".equalsIgnoreCase(direction) ? "r.supplying_location_id" : "r.requesting_location_id";
        String filter = status == null ? "" : " AND r.status = '" + status.name() + "'";                 // enum, not user text
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM dbo.stock_requisition r WHERE " + side + " = ?" + filter, Long.class, locationId);
        List<RequisitionSummary> items = jdbc.query("""
                SELECT r.id, r.doc_no, r.status, q.name AS requesting_name, s.name AS supplying_name, r.created_by, r.created_at,
                       (SELECT COUNT(*) FROM dbo.stock_requisition_line l WHERE l.stock_requisition_id = r.id) AS line_count
                FROM dbo.stock_requisition r
                JOIN dbo.location q ON q.id = r.requesting_location_id
                JOIN dbo.location s ON s.id = r.supplying_location_id
                WHERE """ + " " + side + " = ?" + filter + " ORDER BY r.id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, i) -> new RequisitionSummary(rs.getLong("id"), rs.getString("doc_no"), RequisitionStatus.valueOf(rs.getString("status")),
                        rs.getString("requesting_name"), rs.getString("supplying_name"), rs.getInt("line_count"),
                        rs.getString("created_by"), utc(rs.getTimestamp("created_at"))),
                locationId, (long) p * s, s);
        return new RequisitionPage(items, p, s, total == null ? 0 : total);
    }

    // ---- internals ----

    private List<Line> lines(long requisitionId) {
        return jdbc.query("""
                SELECT rl.id, rl.line_no, rl.product_id, rl.base_qty,
                       COALESCE((SELECT SUM(tl.qty) FROM dbo.stock_transfer_line tl JOIN dbo.stock_transfer t ON t.id = tl.stock_transfer_id
                                 WHERE tl.stock_requisition_line_id = rl.id AND t.status <> 'CANCELLED'), 0) AS carried
                FROM dbo.stock_requisition_line rl WHERE rl.stock_requisition_id = ? ORDER BY rl.line_no""",
                (rs, i) -> new Line(rs.getLong("id"), rs.getInt("line_no"), rs.getLong("product_id"), rs.getBigDecimal("base_qty"),
                        rs.getBigDecimal("carried")), requisitionId);
    }

    private RequisitionView view(long id) {
        record Head(String docNo, String status, long reqLoc, String reqName, long supLoc, String supName, String note,
                    String createdBy, Instant createdAt, long version) {}
        Head h = jdbc.query("""
                SELECT r.doc_no, r.status, r.requesting_location_id, q.name AS q_name, r.supplying_location_id, s.name AS s_name,
                       r.note, r.created_by, r.created_at, r.version
                FROM dbo.stock_requisition r
                JOIN dbo.location q ON q.id = r.requesting_location_id
                JOIN dbo.location s ON s.id = r.supplying_location_id WHERE r.id = ?""",
                (rs, i) -> new Head(rs.getString("doc_no"), rs.getString("status"), rs.getLong("requesting_location_id"),
                        rs.getString("q_name"), rs.getLong("supplying_location_id"), rs.getString("s_name"), rs.getString("note"),
                        rs.getString("created_by"), utc(rs.getTimestamp("created_at")), rs.getLong("version")), id)
                .stream().findFirst().orElseThrow(this::notFound);
        List<RequisitionLineView> lines = jdbc.query("""
                SELECT rl.id, rl.line_no, rl.product_id, p.code, p.name, rl.pack_unit_id, pu.name AS pack_name, pu.base_qty AS pack_size,
                       rl.qty, rl.base_qty,
                       COALESCE((SELECT SUM(tl.qty) FROM dbo.stock_transfer_line tl JOIN dbo.stock_transfer t ON t.id = tl.stock_transfer_id
                                 WHERE tl.stock_requisition_line_id = rl.id AND t.status <> 'CANCELLED'), 0) AS carried,
                       COALESCE((SELECT SUM(sb.qty_on_hand) FROM dbo.stock_balance sb JOIN dbo.batch b ON b.id = sb.batch_id
                                 WHERE sb.location_id = ? AND b.product_id = rl.product_id), 0) AS available
                FROM dbo.stock_requisition_line rl
                JOIN dbo.product p ON p.id = rl.product_id
                JOIN dbo.pack_unit pu ON pu.id = rl.pack_unit_id
                WHERE rl.stock_requisition_id = ? ORDER BY rl.line_no""",
                (rs, i) -> new RequisitionLineView(rs.getLong("id"), rs.getInt("line_no"), rs.getLong("product_id"), rs.getString("code"),
                        rs.getString("name"), rs.getLong("pack_unit_id"), rs.getString("pack_name"), rs.getBigDecimal("pack_size"),
                        rs.getBigDecimal("qty"), rs.getBigDecimal("base_qty"), rs.getBigDecimal("carried"),
                        TransferMath.outstanding(rs.getBigDecimal("base_qty"), rs.getBigDecimal("carried")), rs.getBigDecimal("available")),
                h.supLoc(), id);
        List<CarryingTransfer> carrying = jdbc.query("SELECT id, doc_no, status FROM dbo.stock_transfer WHERE stock_requisition_id = ? ORDER BY id",
                (rs, i) -> new CarryingTransfer(rs.getLong("id"), rs.getString("doc_no"), TransferStatus.valueOf(rs.getString("status"))), id);
        return new RequisitionView(id, h.docNo(), RequisitionStatus.valueOf(h.status()), h.reqLoc(), h.reqName(), h.supLoc(), h.supName(),
                h.note(), h.createdBy(), h.createdAt(), h.version(), lines, carrying);
    }

    private StockRequisition lock(long id, Long version) {
        StockRequisition req = requisitions.lockById(id).orElseThrow(this::notFound);
        if (version == null || req.getVersion() != version + 1) {          // FORCE_INCREMENT bumps as it locks (T7)
            throw new ObjectOptimisticLockingFailureException(StockRequisition.class, id);
        }
        return req;
    }

    private Optional<Place> place(long id) {
        return jdbc.query("""
                SELECT l.id, l.name, l.location_type, l.branch_id, b.company_id, l.is_active
                FROM dbo.location l JOIN dbo.branch b ON b.id = l.branch_id WHERE l.id = ?""",
                (rs, i) -> new Place(rs.getLong("id"), rs.getString("name"), rs.getString("location_type"), rs.getLong("branch_id"),
                        rs.getLong("company_id"), rs.getBoolean("is_active")), id).stream().findFirst();
    }

    private BusinessException notFound() {
        return new BusinessException(TransferErrors.REQUISITION_NOT_FOUND, "No such requisition here.", Map.of());
    }

    private static BusinessException rejected(List<Problem> problems) {
        return new BusinessException(TransferErrors.TRANSFER_RULES_VIOLATED, "The requisition can't be saved.",
                Map.of("violations", problems.stream().map(Problem::code).distinct().toList(),
                        "lines", problems.stream().map(p -> Map.of("line", p.line(), "code", p.code())).toList()));
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static Instant utc(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime().toInstant(ZoneOffset.UTC);
    }
}