package np.pharmaplus.inventory.internal;

import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Transfer;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.inventory.api.TransferDtos.*;
import np.pharmaplus.inventory.api.TransferErrors;
import np.pharmaplus.inventory.api.TransferKind;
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
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;

/** ADR-025 T1–T3, T7. Stock only ever moves through StockService.transfer. */
@Service
@Transactional
class StockTransferService {

    static final ZoneId NEPAL = ZoneId.of("Asia/Kathmandu");
    static final String DOC_TYPE = "STOCK_TRANSFER";
    static final int MAX_LINES = 100;

    static final String DESTINATION_REQUIRED = "DESTINATION_REQUIRED";
    static final String DESTINATION_INVALID = "DESTINATION_INVALID";
    static final String DIFFERENT_COMPANY = "DIFFERENT_COMPANY";
    static final String NO_LINES = "NO_LINES";
    static final String TOO_MANY_LINES = "TOO_MANY_LINES";
    static final String BATCH_REQUIRED = "BATCH_REQUIRED";
    static final String DUPLICATE_BATCH = "DUPLICATE_BATCH";
    static final String QTY_INVALID = "QTY_INVALID";
    static final String NOT_DRAFT = "NOT_DRAFT";
    static final String WRONG_KIND = "WRONG_KIND";
    static final String NOT_DISPATCHED = "NOT_DISPATCHED";
    static final String TRANSIT_LOCATION_MISSING = "TRANSIT_LOCATION_MISSING";
    static final String RECEIVER_IS_DISPATCHER = "RECEIVER_IS_DISPATCHER";
    static final String RECEIVED_QTY_REQUIRED = "RECEIVED_QTY_REQUIRED";

    record Problem(int line, String code) {}
    record Place(long id, String name, String type, long branchId, long companyId, boolean active) {}

    private final StockTransferRepository transfers;
    private final StockService stock;
    private final DocumentNumbers numbers;
    private final BsCalendar calendar;
    private final AuditLog audit;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final RequisitionStatusRefresher refresher;

    StockTransferService(StockTransferRepository transfers, StockService stock, DocumentNumbers numbers, BsCalendar calendar,
                         AuditLog audit, JdbcTemplate jdbc, Clock clock, RequisitionStatusRefresher refresher) {
        this.transfers = transfers;
        this.stock = stock;
        this.numbers = numbers;
        this.calendar = calendar;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
        this.refresher = refresher;
    }

    // ---- drafts (at the source) ----

    public TransferView create(long fromLocationId, CreateTransferRequest r) {
        return create(fromLocationId, r, null, Map.of());
    }

    /** File 4 (requisitions) passes the requisition and, per batch, the requisition line it serves. */
    TransferView create(long fromLocationId, CreateTransferRequest r, Long requisitionId, Map<Long, Long> requisitionLineByBatch) {
        Place from = place(fromLocationId).orElseThrow(this::notFound);
        List<Problem> problems = new ArrayList<>();
        Place to = r.toLocationId() == null ? null : place(r.toLocationId()).orElse(null);
        if (r.toLocationId() == null) problems.add(new Problem(0, DESTINATION_REQUIRED));
        else if (to == null || !to.active() || to.id() == from.id() || "IN_TRANSIT".equals(to.type()) || "DISPOSAL".equals(to.type())) {
            problems.add(new Problem(0, DESTINATION_INVALID));
        } else if (to.companyId() != from.companyId()) problems.add(new Problem(0, DIFFERENT_COMPANY));     // T2
        if (!problems.isEmpty()) throw rejected(problems);

        TransferKind kind = to.branchId() == from.branchId() ? TransferKind.IN_BRANCH : TransferKind.BETWEEN_BRANCHES;
        StockTransfer t = new StockTransfer(from.companyId(), kind, from.id(), to.id(), requisitionId, clean(r.note()));
        fill(t, r.lines(), requisitionLineByBatch);
        return view(transfers.saveAndFlush(t));
    }

    public TransferView update(long fromLocationId, long id, UpdateTransferRequest r) {
        StockTransfer t = lockAtSource(fromLocationId, id, r.version());
        requireDraft(t);
        Map<Long, Long> keep = new HashMap<>();                              // a filled requisition keeps its links
        t.getLines().forEach(l -> { if (l.getRequisitionLineId() != null) keep.put(l.getBatchId(), l.getRequisitionLineId()); });
        t.clearLines();
        transfers.flush();                                                   // two-phase replace: delete, then insert
        t.setNote(clean(r.note()));
        fill(t, r.lines(), keep);
        return view(transfers.saveAndFlush(t));
    }

    public TransferView cancel(long fromLocationId, long id, long version) {
        StockTransfer t = lockAtSource(fromLocationId, id, version);
        requireDraft(t);
        t.cancel();
        audit.record(AuditEvent.of(AuditAction.STOCK_TRANSFER_CANCELLED).entity("StockTransfer", t.getId()).after(Map.of("lines", t.getLines().size())));
        StockTransfer saved = transfers.saveAndFlush(t);
        if (saved.getRequisitionId() != null) refresher.refresh(saved.getRequisitionId());   // T5: the request may reopen
        return view(saved);
    }

    // ---- moving stock ----

    /** T1: within a branch, everything moves now. */
    public TransferView post(long fromLocationId, long id, long version) {
        StockTransfer t = lockAtSource(fromLocationId, id, version);
        requireDraft(t);
        if (t.getKind() != TransferKind.IN_BRANCH) throw rejected(List.of(new Problem(0, WRONG_KIND)));
        String docNo = number(t);
        move(t, t.getFromLocationId(), t.getToLocationId(), l -> l.getQty(), "TR " + docNo);
        t.post(docNo);
        audit.record(AuditEvent.of(AuditAction.STOCK_TRANSFER_POSTED).entity("StockTransfer", t.getId()).after(Map.of("docNo", docNo)));
        return view(transfers.saveAndFlush(t));
    }

    /** T2: between branches, out of the source into the sending branch's IN_TRANSIT location. */
    public TransferView dispatch(long fromLocationId, long id, long version) {
        StockTransfer t = lockAtSource(fromLocationId, id, version);
        requireDraft(t);
        if (t.getKind() != TransferKind.BETWEEN_BRANCHES) throw rejected(List.of(new Problem(0, WRONG_KIND)));
        Long transit = transitOf(t.getFromLocationId());
        if (transit == null) throw rejected(List.of(new Problem(0, TRANSIT_LOCATION_MISSING)));
        String docNo = number(t);
        move(t, t.getFromLocationId(), transit, l -> l.getQty(), "TR " + docNo);
        t.dispatch(docNo, transit, username(), Instant.now(clock));
        audit.record(AuditEvent.of(AuditAction.STOCK_TRANSFER_DISPATCHED).entity("StockTransfer", t.getId()).after(Map.of("docNo", docNo)));
        return view(transfers.saveAndFlush(t));
    }

    /** T3: at the destination, by someone other than the dispatcher; what arrived moves, the rest is a discrepancy. */
    public TransferView receive(long toLocationId, long id, ReceiveRequest r) {
        StockTransfer t = transfers.lockById(id).filter(x -> x.getToLocationId() == toLocationId).orElseThrow(this::notFound);
        checkVersion(t, r.version());
        if (t.getStatus() != TransferStatus.DISPATCHED) throw rejected(List.of(new Problem(0, NOT_DISPATCHED)));
        String me = username();
        if (me.equalsIgnoreCase(t.getDispatchedBy())) throw rejected(List.of(new Problem(0, RECEIVER_IS_DISPATCHER)));

        Map<Long, BigDecimal> received = new HashMap<>();
        (r.lines() == null ? List.<ReceiveLineRequest>of() : r.lines()).forEach(x -> { if (x.lineId() != null) received.put(x.lineId(), x.receivedQty()); });
        List<Problem> problems = new ArrayList<>();
        for (StockTransferLine l : t.getLines()) {
            BigDecimal q = received.get(l.getId());
            if (q == null || q.signum() < 0 || q.stripTrailingZeros().scale() > 3) problems.add(new Problem(l.getLineNo(), RECEIVED_QTY_REQUIRED));
        }
        if (!problems.isEmpty()) throw rejected(problems);

        Map<Long, TransferMath.Arrival> arrivals = new HashMap<>();
        t.getLines().forEach(l -> arrivals.put(l.getId(), TransferMath.arrival(l.getQty(), received.get(l.getId()))));
        move(t, t.getTransitLocationId(), t.getToLocationId(), l -> arrivals.get(l.getId()).moved(), "TR " + t.getDocNo());
        for (StockTransferLine l : t.getLines()) {
            TransferMath.Arrival a = arrivals.get(l.getId());
            l.setReceivedQty(received.get(l.getId()));
            if (!a.clean()) {
                jdbc.update("""
                        INSERT INTO dbo.transfer_discrepancy (stock_transfer_line_id, kind, qty, status, created_at, created_by, updated_at, updated_by)
                        VALUES (?, ?, ?, 'OPEN', SYSUTCDATETIME(), ?, SYSUTCDATETIME(), ?)""",
                        l.getId(), a.discrepancy().name(), a.discrepancyQty(), me, me);
            }
        }
        t.receive(me, Instant.now(clock));
        audit.record(AuditEvent.of(AuditAction.STOCK_TRANSFER_RECEIVED).entity("StockTransfer", t.getId())
                .after(Map.of("docNo", t.getDocNo(), "discrepancies", arrivals.values().stream().filter(a -> !a.clean()).count())));
        return view(transfers.saveAndFlush(t));
    }

    // ---- reads (either end) ----

    @Transactional(readOnly = true)
    public TransferView get(long locationId, long id) {
        return view(transfers.findById(id)
                .filter(t -> t.getFromLocationId() == locationId || t.getToLocationId() == locationId)
                .orElseThrow(this::notFound));
    }

    /** direction: OUT (sent from here) or IN (coming here). */
    @Transactional(readOnly = true)
    public TransferPage list(long locationId, String direction, TransferStatus status, int page, int size) {
        int p = Math.max(page, 0);
        int s = Math.clamp(size, 1, 100);
        String side = "IN".equalsIgnoreCase(direction) ? "t.to_location_id" : "t.from_location_id";
        String filter = status == null ? "" : " AND t.status = '" + status.name() + "'";                 // enum, not user text
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM dbo.stock_transfer t WHERE " + side + " = ?" + filter, Long.class, locationId);
        List<TransferSummary> items = jdbc.query("""
                SELECT t.id, t.doc_no, t.kind, t.status, f.name AS from_name, d.name AS to_name, t.created_by, t.created_at,
                       (SELECT COUNT(*) FROM dbo.stock_transfer_line l WHERE l.stock_transfer_id = t.id) AS line_count
                FROM dbo.stock_transfer t
                JOIN dbo.location f ON f.id = t.from_location_id
                JOIN dbo.location d ON d.id = t.to_location_id
                WHERE """ + " " + side + " = ?" + filter + " ORDER BY t.id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, i) -> new TransferSummary(rs.getLong("id"), rs.getString("doc_no"), TransferKind.valueOf(rs.getString("kind")),
                        TransferStatus.valueOf(rs.getString("status")), rs.getString("from_name"), rs.getString("to_name"),
                        rs.getInt("line_count"), rs.getString("created_by"), utc(rs.getTimestamp("created_at"))),
                locationId, (long) p * s, s);
        return new TransferPage(items, p, s, total == null ? 0 : total);
    }

    // ---- internals ----

    private void fill(StockTransfer t, List<TransferLineRequest> req, Map<Long, Long> requisitionLineByBatch) {
        List<TransferLineRequest> lines = req == null ? List.of() : req;
        List<Problem> problems = new ArrayList<>();
        if (lines.isEmpty()) problems.add(new Problem(0, NO_LINES));
        if (lines.size() > MAX_LINES) problems.add(new Problem(0, TOO_MANY_LINES));
        Set<Long> seen = new HashSet<>();
        Map<Long, Long> productOf = productsOf(lines.stream().map(TransferLineRequest::batchId).filter(Objects::nonNull).toList());
        for (int i = 0; i < Math.min(lines.size(), MAX_LINES); i++) {
            int n = i + 1;
            TransferLineRequest l = lines.get(i);
            if (l.batchId() == null || !productOf.containsKey(l.batchId())) { problems.add(new Problem(n, BATCH_REQUIRED)); continue; }
            if (!seen.add(l.batchId())) { problems.add(new Problem(n, DUPLICATE_BATCH)); continue; }
            if (l.qty() == null || l.qty().signum() <= 0 || l.qty().stripTrailingZeros().scale() > 3) problems.add(new Problem(n, QTY_INVALID));
        }
        if (!problems.isEmpty()) throw rejected(problems);
        for (TransferLineRequest l : lines) {
            t.addLine(productOf.get(l.batchId()), l.batchId(), l.qty().stripTrailingZeros(), requisitionLineByBatch.get(l.batchId()));
        }
    }

    /** T7: all product locks first (id order), then one StockService.transfer per line. Not enough stock → 409, all rolls back. */
    private void move(StockTransfer t, long from, long to, java.util.function.Function<StockTransferLine, BigDecimal> howMuch, String reason) {
        stock.lockProducts(t.getLines().stream().map(StockTransferLine::getProductId).toList());
        for (StockTransferLine l : t.getLines()) {
            BigDecimal q = howMuch.apply(l);
            if (q.signum() <= 0) continue;                                      // nothing of this line arrived
            stock.transfer(new Transfer(from, to, l.getBatchId(), new Qty(q.stripTrailingZeros()),
                    new DocRef(DOC_TYPE, t.getId(), l.getId()), reason));
        }
    }

    private String number(StockTransfer t) {
        Place from = place(t.getFromLocationId()).orElseThrow(this::notFound);
        return numbers.next(t.getCompanyId(), from.branchId(), DocType.STOCK_TRANSFER, calendar.toBs(LocalDate.now(clock.withZone(NEPAL)))).value();
    }

    private Optional<Place> place(long id) {
        return jdbc.query("""
                SELECT l.id, l.name, l.location_type, l.branch_id, b.company_id, l.is_active
                FROM dbo.location l JOIN dbo.branch b ON b.id = l.branch_id WHERE l.id = ?""",
                (rs, i) -> new Place(rs.getLong("id"), rs.getString("name"), rs.getString("location_type"), rs.getLong("branch_id"),
                        rs.getLong("company_id"), rs.getBoolean("is_active")), id).stream().findFirst();
    }

    /** T2: the sending branch's active IN_TRANSIT location, lowest id first. */
    private Long transitOf(long locationId) {
        return jdbc.query("""
                SELECT TOP (1) q.id FROM dbo.location q JOIN dbo.location s ON s.branch_id = q.branch_id
                WHERE s.id = ? AND q.location_type = 'IN_TRANSIT' AND q.is_active = 1 ORDER BY q.id""",
                (rs, i) -> rs.getLong("id"), locationId).stream().findFirst().orElse(null);
    }

    private Map<Long, Long> productsOf(List<Long> batchIds) {
        Map<Long, Long> out = new HashMap<>();
        for (Long id : new HashSet<>(batchIds)) {
            jdbc.query("SELECT id, product_id FROM dbo.batch WHERE id = ?", rs -> { out.put(rs.getLong(1), rs.getLong(2)); }, id);
        }
        return out;
    }

    private StockTransfer lockAtSource(long fromLocationId, long id, Long version) {
        StockTransfer t = transfers.lockById(id).filter(x -> x.getFromLocationId() == fromLocationId).orElseThrow(this::notFound);
        checkVersion(t, version);
        return t;
    }

    private static void checkVersion(StockTransfer t, Long version) {
        if (version == null || t.getVersion() != version + 1) {             // FORCE_INCREMENT bumps as it locks (T7)
            throw new ObjectOptimisticLockingFailureException(StockTransfer.class, t.getId());
        }
    }

    private static void requireDraft(StockTransfer t) {
        if (t.getStatus() != TransferStatus.DRAFT) throw rejected(List.of(new Problem(0, NOT_DRAFT)));
    }

    private BusinessException notFound() {
        return new BusinessException(TransferErrors.TRANSFER_NOT_FOUND, "No such transfer here.", Map.of());
    }

    private static BusinessException rejected(List<Problem> problems) {
        return new BusinessException(TransferErrors.TRANSFER_RULES_VIOLATED, "The transfer can't be saved.",
                Map.of("violations", problems.stream().map(Problem::code).distinct().toList(),
                        "lines", problems.stream().map(p -> Map.of("line", p.line(), "code", p.code())).toList()));
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String username() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p) return p.getUsername();
        throw new IllegalStateException("Transfers need a signed-in user");
    }

    private static Instant utc(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime().toInstant(ZoneOffset.UTC);
    }

    private TransferView view(StockTransfer t) {
        Map<Long, String> names = new HashMap<>();
        jdbc.query("SELECT id, name FROM dbo.location WHERE id IN (?, ?)", rs -> { names.put(rs.getLong(1), rs.getString(2)); },
                t.getFromLocationId(), t.getToLocationId());
        record Info(String code, String name, String batchNo, LocalDate expiry, Long dId, String dKind, BigDecimal dQty, String dStatus) {}
        Map<Long, Info> info = new HashMap<>();
        jdbc.query("""
                SELECT l.id, p.code, p.name, b.batch_no, b.expiry_date, d.id AS d_id, d.kind, d.qty AS d_qty, d.status AS d_status
                FROM dbo.stock_transfer_line l
                JOIN dbo.product p ON p.id = l.product_id
                JOIN dbo.batch b ON b.id = l.batch_id
                LEFT JOIN dbo.transfer_discrepancy d ON d.stock_transfer_line_id = l.id
                WHERE l.stock_transfer_id = ?""", rs -> {
            Date e = rs.getDate("expiry_date");
            long dId = rs.getLong("d_id");
            info.put(rs.getLong("id"), new Info(rs.getString("code"), rs.getString("name"), rs.getString("batch_no"),
                    e == null ? null : e.toLocalDate(), rs.wasNull() ? null : dId, rs.getString("kind"), rs.getBigDecimal("d_qty"),
                    rs.getString("d_status")));
        }, t.getId());
        List<TransferLineView> lines = t.getLines().stream().map(l -> {
            Info x = info.getOrDefault(l.getId(), new Info(null, null, null, null, null, null, null, null));
            return new TransferLineView(l.getId(), l.getLineNo(), l.getProductId(), x.code(), x.name(), l.getBatchId(), x.batchNo(),
                    x.expiry(), l.getQty(), l.getReceivedQty(), x.dId(), x.dKind(), x.dQty(), x.dStatus());
        }).toList();
        return new TransferView(t.getId(), t.getDocNo(), t.getKind(), t.getStatus(), t.getFromLocationId(),
                names.get(t.getFromLocationId()), t.getToLocationId(), names.get(t.getToLocationId()), t.getTransitLocationId(),
                t.getRequisitionId(), t.getNote(), t.getCreatedBy(), t.getCreatedAt(), t.getDispatchedBy(), t.getDispatchedAt(),
                t.getReceivedBy(), t.getReceivedAt(), t.getVersion(), lines);
    }

    /** Same-company active locations other than this one: destinations / suppliers to pick from (names only). */
    @Transactional(readOnly = true)
    public List<np.pharmaplus.inventory.api.InventoryDtos.LocationOption> peers(long locationId) {
        Place here = place(locationId).orElseThrow(this::notFound);
        return jdbc.query("""
                SELECT l.id, l.code, l.name, l.location_type, b.id AS branch_id, b.name AS branch_name, c.id AS company_id,
                        c.name AS company_name, l.allows_sale
                FROM dbo.location l JOIN dbo.branch b ON b.id = l.branch_id JOIN dbo.company c ON c.id = b.company_id
                WHERE c.id = ? AND l.id <> ? AND l.is_active = 1 AND b.is_active = 1
                ORDER BY b.name, l.name""",
                (rs, i) -> new np.pharmaplus.inventory.api.InventoryDtos.LocationOption(rs.getLong("id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("location_type"), rs.getLong("branch_id"), rs.getString("branch_name"),
                        rs.getLong("company_id"), rs.getString("company_name"), rs.getBoolean("allows_sale")),
                here.companyId(), here.id());
    }
}