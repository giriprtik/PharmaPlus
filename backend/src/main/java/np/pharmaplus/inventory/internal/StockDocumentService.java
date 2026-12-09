package np.pharmaplus.inventory.internal;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import np.pharmaplus.catalog.api.ProductCatalog;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.api.ScopeTarget;
import np.pharmaplus.inventory.api.*;
import np.pharmaplus.inventory.api.InventoryDtos.PageView;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockDocumentDtos.LineView;
import np.pharmaplus.inventory.api.StockDocumentDtos.StockDocumentSummary;
import np.pharmaplus.inventory.api.StockDocumentDtos.StockDocumentView;
import np.pharmaplus.inventory.internal.StockDocumentRules.LineInput;
import np.pharmaplus.inventory.internal.StockDocumentRules.Violation;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.calendar.BsCalendarTable;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.numbering.DocType;
import np.pharmaplus.shared.numbering.DocumentNumbers;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static np.pharmaplus.inventory.api.StockDocumentStatus.*;
import static np.pharmaplus.inventory.api.StockDocumentType.ADJUSTMENT;
import static np.pharmaplus.inventory.api.StockDocumentType.OPENING;

/** ADR-021 S14–S17: opening stock and adjustments as documents; stock moves only on POST, all lines or none. */
@Service
@Transactional
class StockDocumentService {

    static final String OPENING_CLOSED = "OPENING_CLOSED";
    static final String PRODUCT_NOT_FOUND = "PRODUCT_NOT_FOUND";
    static final String PRODUCT_INACTIVE = "PRODUCT_INACTIVE";
    static final String BATCH_NOT_FOR_PRODUCT = "BATCH_NOT_FOR_PRODUCT";
    static final String TYPE_REQUIRED = "TYPE_REQUIRED";
    static final String VERSION_REQUIRED = "VERSION_REQUIRED";
    static final String REJECT_REASON_REQUIRED = "REJECT_REASON_REQUIRED";
    static final String NOTE_TOO_LONG = "NOTE_TOO_LONG";
    static final int MAX_NOTE = 500;
    static final int MAX_LEDGER_REASON = 200;

    private final StockDocumentRepository documents;
    private final BatchRepository batches;
    private final DefaultStockService stock;
    private final ProductCatalog catalog;
    private final OrganizationHierarchy hierarchy;
    private final DocumentNumbers numbers;
    private final BsCalendar calendar;
    private final AuditLog audit;
    private final JdbcTemplate jdbc;
    private final EntityManager em;
    private final Clock clock;

    StockDocumentService(StockDocumentRepository documents, BatchRepository batches, DefaultStockService stock,
                         ProductCatalog catalog, OrganizationHierarchy hierarchy, DocumentNumbers numbers,
                         BsCalendar calendar, AuditLog audit, JdbcTemplate jdbc, EntityManager em, Clock clock) {
        this.documents = documents;
        this.batches = batches;
        this.stock = stock;
        this.catalog = catalog;
        this.hierarchy = hierarchy;
        this.numbers = numbers;
        this.calendar = calendar;
        this.audit = audit;
        this.jdbc = jdbc;
        this.em = em;
        this.clock = clock;
    }

    // ---- reads ----

    @Transactional(readOnly = true)
    PageView<StockDocumentSummary> list(long locationId, StockDocumentType type, StockDocumentStatus status,
                                        int page, int size) {
        int pageSize = Math.clamp(size, 1, 100);
        var result = documents.search(locationId, type, status,
                PageRequest.of(Math.max(page, 0), pageSize, Sort.by(Sort.Direction.DESC, "id")));
        return new PageView<>(result.map(StockDocumentService::summary).getContent(), Math.max(page, 0), pageSize,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    StockDocumentView get(long locationId, long id) {
        return view(documents.findById(id).filter(d -> d.getLocationId() == locationId).orElseThrow(this::notFound));
    }

    // ---- changes ----

    StockDocumentView create(long locationId, StockDocumentType type, String note, List<LineInput> lines) {
        if (type == null) throw violations(List.of(new Violation(0, TYPE_REQUIRED)));
        ScopeTarget target = target(locationId);
        validate(type, lines, note);
        var doc = new StockDocument(type, target.companyId(), locationId, clean(note));
        addLines(doc, lines);
        documents.saveAndFlush(doc);
        record(AuditAction.STOCK_DOCUMENT_CREATED, doc);
        return view(doc);
    }

    StockDocumentView update(long locationId, long id, Integer version, String note, List<LineInput> lines) {
        StockDocument doc = lockForChange(locationId, id, version);
        if (doc.getStatus() != DRAFT) throw state(doc, "EDIT");
        validate(doc.getType(), lines, note);
        doc.setNote(clean(note));
        doc.getLines().clear();
        documents.flush();                // deletes before inserts: (document_id, line_no) is unique
        addLines(doc, lines);
        documents.flush();
        record(AuditAction.STOCK_DOCUMENT_UPDATED, doc);
        return view(doc);
    }

    StockDocumentView submit(long locationId, long id, Integer version) {
        StockDocument doc = lockForChange(locationId, id, version);
        requireMove(doc, SUBMITTED);
        validate(doc.getType(), inputs(doc), doc.getNote());      // a product may have been deactivated since
        doc.submit(nextNumber(doc), currentUser(), now());
        documents.flush();
        record(AuditAction.STOCK_DOCUMENT_SUBMITTED, doc);
        return view(doc);
    }

    StockDocumentView post(long locationId, long id, Integer version) {
        StockDocument doc = lockForChange(locationId, id, version);
        requireMove(doc, POSTED);
        String user = currentUser();
        if (doc.getType() == ADJUSTMENT && !StockDocumentRules.isSecondPerson(doc.getSubmittedBy(), user)) {
            throw secondPerson();
        }
        validate(doc.getType(), inputs(doc), doc.getNote());
        if (doc.getType() == OPENING && hasRealMovements(locationId)) {
            throw violations(List.of(new Violation(0, OPENING_CLOSED)));
        }
        String docNo = doc.getDocNo() != null ? doc.getDocNo() : nextNumber(doc);
        apply(doc);                        // INSUFFICIENT_STOCK etc. roll everything back, number included
        doc.post(docNo, user, now());
        documents.flush();
        record(AuditAction.STOCK_DOCUMENT_POSTED, doc);
        return view(doc);
    }

    StockDocumentView reject(long locationId, long id, Integer version, String reason) {
        StockDocument doc = lockForChange(locationId, id, version);
        requireMove(doc, REJECTED);
        String user = currentUser();
        if (!StockDocumentRules.isSecondPerson(doc.getSubmittedBy(), user)) throw secondPerson();   // own: cancel
        String why = clean(reason);
        if (why == null) throw violations(List.of(new Violation(0, REJECT_REASON_REQUIRED)));
        if (why.length() > MAX_NOTE) throw violations(List.of(new Violation(0, NOTE_TOO_LONG)));
        doc.reject(user, now(), why);
        documents.flush();
        record(AuditAction.STOCK_DOCUMENT_REJECTED, doc);
        return view(doc);
    }

    StockDocumentView cancel(long locationId, long id, Integer version) {
        StockDocument doc = lockForChange(locationId, id, version);
        requireMove(doc, CANCELLED);
        doc.cancel(currentUser(), now());
        documents.flush();
        record(AuditAction.STOCK_DOCUMENT_CANCELLED, doc);
        return view(doc);
    }

    // ---- posting ----

        /** Product locks first (id order), then lines grouped by product, inbound before outbound. */
        private void apply(StockDocument doc) {
            var lines = new ArrayList<>(doc.getLines());
            stock.lockProducts(lines.stream().map(StockDocumentLine::getProductId).toList());
            lines.sort(Comparator.comparingLong(StockDocumentLine::getProductId)
                    .thenComparing(l -> l.getDirection() == Direction.IN ? 0 : 1)
                    .thenComparingInt(StockDocumentLine::getLineNo));
    
            for (StockDocumentLine line : lines) {
                DocRef ref = new DocRef(doc.getType().name(), doc.getId(), line.getId());   // ledger row → exact line
                Qty qty = new Qty(line.getQty().stripTrailingZeros());
                MovementType type = StockDocumentRules.movement(doc.getType(), line.getDirection());
                String why = ledgerReason(line);
                if (doc.getType() == OPENING) {
                    stock.receive(new Receive(doc.getLocationId(), line.getProductId(), line.getBatchNo(), line.getMfgDate(),
                            line.getExpiryDate(), qty, type, ref, why));
                } else if (line.getDirection() == Direction.IN) {
                    Batch batch = batches.findById(line.getBatchId()).orElseThrow(this::notFound);
                    stock.receive(new Receive(doc.getLocationId(), line.getProductId(), batch.getBatchNo(),
                            batch.getMfgDate(), batch.getExpiryDate(), qty, type, ref, why));
                } else {
                    stock.issue(new Issue(doc.getLocationId(), line.getBatchId(), qty, type, ref, why));
                }
            }
        }

    /** S17: opening only until the first sale, receipt, transfer or adjustment here. */
    private boolean hasRealMovements(long locationId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM dbo.stock_ledger WHERE location_id = ? AND movement_type <> 'OPENING'""",
                Integer.class, locationId);
        return n != null && n > 0;
    }

    private String nextNumber(StockDocument doc) {
        ScopeTarget t = target(doc.getLocationId());
        DocType type = doc.getType() == OPENING ? DocType.STOCK_OPENING : DocType.STOCK_ADJUSTMENT;
        return numbers.next(t.companyId(), t.branchId(), type, calendar.toBs(today())).value();
    }

    // ---- checks ----

    private void validate(StockDocumentType type, List<LineInput> lines, String note) {
        List<Violation> found = new ArrayList<>(StockDocumentRules.violations(type, lines));
        if (note != null && note.strip().length() > MAX_NOTE) found.add(new Violation(0, NOTE_TOO_LONG));
        if (lines != null) {
            for (int i = 0; i < lines.size(); i++) {
                LineInput l = lines.get(i);
                int n = i + 1;
                if (l.productId() != null) {
                    var facts = catalog.facts(l.productId());
                    if (facts.isEmpty()) found.add(new Violation(n, PRODUCT_NOT_FOUND));
                    // writing off stock of a discontinued product must stay possible: only inbound needs active
                    else if (!facts.get().active() && l.direction() == Direction.IN) found.add(new Violation(n, PRODUCT_INACTIVE));
                }
                if (type == ADJUSTMENT && l.batchId() != null) {
                    boolean belongs = batches.findById(l.batchId())
                            .map(b -> Objects.equals(b.getProductId(), l.productId())).orElse(false);
                    if (!belongs) found.add(new Violation(n, BATCH_NOT_FOR_PRODUCT));
                }
            }
        }
        if (!found.isEmpty()) throw violations(found);
    }

    /** Row lock + the caller's version (409 if stale) + force a version bump (line-only edits don't dirty the parent). */
    private StockDocument lockForChange(long locationId, long id, Integer version) {
        if (version == null) throw violations(List.of(new Violation(0, VERSION_REQUIRED)));
        StockDocument doc = documents.lockById(id).filter(d -> d.getLocationId() == locationId)
                .orElseThrow(this::notFound);
        if (((Number) doc.getVersion()).longValue() != version) {
            throw new ObjectOptimisticLockingFailureException(StockDocument.class, id);
        }
        em.lock(doc, LockModeType.PESSIMISTIC_FORCE_INCREMENT);   // was OPTIMISTIC_FORCE_INCREMENT: a no-op under PESSIMISTIC_WRITE
        return doc;
    }

    private static void requireMove(StockDocument doc, StockDocumentStatus to) {
        if (!StockDocumentRules.canMove(doc.getType(), doc.getStatus(), to)) throw state(doc, to.name());
    }

    private ScopeTarget target(long locationId) {
        return hierarchy.targetOf(AccessScope.location(locationId)).orElseThrow(() -> new BusinessException(
                InventoryErrors.REFERENCE_NOT_FOUND, "The location doesn't exist.", Map.of("locationId", locationId)));
    }

    // ---- helpers ----

    private static void addLines(StockDocument doc, List<LineInput> lines) {
        for (int i = 0; i < lines.size(); i++) doc.addLine(i + 1, lines.get(i));
    }

    private static List<LineInput> inputs(StockDocument doc) {
        return doc.getLines().stream().map(StockDocumentLine::toInput).toList();
    }

    private static String ledgerReason(StockDocumentLine line) {
        String text = line.getReason() == null ? line.getNote()
                : line.getReason().name() + (line.getNote() == null ? "" : ": " + line.getNote());
        return text == null || text.length() <= MAX_LEDGER_REASON ? text : text.substring(0, MAX_LEDGER_REASON);
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static String currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p) return p.getUsername();
        throw new IllegalStateException("Stock documents need a signed-in user");
    }

    private Instant now() {
        return Instant.now(clock);
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(DefaultStockService.NEPAL));
    }

    private void record(AuditAction action, StockDocument doc) {
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("type", doc.getType().name());
        after.put("status", doc.getStatus().name());
        after.put("locationId", doc.getLocationId());
        after.put("docNo", doc.getDocNo());
        after.put("lines", doc.getLines().size());
        if (doc.getRejectReason() != null) after.put("rejectReason", doc.getRejectReason());
        audit.record(AuditEvent.of(action).entity("STOCK_DOCUMENT", doc.getId()).after(after));
    }

    private BusinessException notFound() {
        return new BusinessException(InventoryErrors.STOCK_DOCUMENT_NOT_FOUND, "No such stock document here.", Map.of());
    }

    private static BusinessException secondPerson() {
        return new BusinessException(InventoryErrors.SECOND_PERSON_REQUIRED,
                "Another person must approve or reject this adjustment.", Map.of());
    }

    private static BusinessException state(StockDocument doc, String target) {
        return new BusinessException(InventoryErrors.STOCK_DOCUMENT_STATE,
                "A " + doc.getStatus() + " document can't do that.",
                Map.of("status", doc.getStatus().name(), "target", target));
    }

    /** details.violations = codes (as elsewhere in inventory); details.lines = which line each one is on. */
    private static BusinessException violations(List<Violation> found) {
        return new BusinessException(InventoryErrors.INVENTORY_RULES_VIOLATED, "The stock document breaks inventory rules.",
                Map.of("violations", found.stream().map(Violation::code).distinct().toList(),
                        "lines", found.stream().map(v -> Map.of("line", v.line(), "code", v.code())).toList()));
    }

    // ---- views ----

        private StockDocumentView view(StockDocument doc) {
        Set<Long> batchIds = new HashSet<>();
        Set<Long> productIds = new HashSet<>();
        doc.getLines().forEach(l -> {
            productIds.add(l.getProductId());
            if (l.getBatchId() != null) batchIds.add(l.getBatchId());
        });
        Map<Long, String> batchNos = new HashMap<>();
        for (Long batchId : batchIds) batches.findById(batchId).ifPresent(b -> batchNos.put(b.getId(), b.getBatchNo()));
        Map<Long, String[]> products = new HashMap<>();          // id → {code, name}; read join (ADR-021 S13)
        if (!productIds.isEmpty()) {
            new NamedParameterJdbcTemplate(jdbc).query("SELECT id, code, name FROM dbo.product WHERE id IN (:ids)",
                    Map.of("ids", productIds),
                    rs -> { products.put(rs.getLong("id"), new String[] {rs.getString("code"), rs.getString("name")}); });
        }

        List<LineView> lines = doc.getLines().stream().map(l -> {
            String[] p = products.getOrDefault(l.getProductId(), new String[] {null, null});
            return new LineView(l.getLineNo(), l.getProductId(), p[0], p[1], l.getBatchId(),
                    l.getBatchId() != null ? batchNos.get(l.getBatchId()) : l.getBatchNo(), l.getMfgDate(),
                    l.getExpiryDate(), l.getDirection(), l.getQty(), l.getReason(), l.getNote());
        }).toList();
        return new StockDocumentView(doc.getId(), doc.getType(), doc.getDocNo(), doc.getStatus(), doc.getLocationId(),
                doc.getNote(), doc.getCreatedBy(), doc.getCreatedAt(), doc.getSubmittedBy(), doc.getSubmittedAt(),
                doc.getDecidedBy(), doc.getDecidedAt(), doc.getRejectReason(),
                ((Number) doc.getVersion()).longValue(), lines);
    }

    private static StockDocumentSummary summary(StockDocument doc) {
        return new StockDocumentSummary(doc.getId(), doc.getType(), doc.getDocNo(), doc.getStatus(), doc.getCreatedBy(),
                doc.getCreatedAt(), doc.getSubmittedBy(), doc.getDecidedBy(), ((Number) doc.getVersion()).longValue());
    }
}