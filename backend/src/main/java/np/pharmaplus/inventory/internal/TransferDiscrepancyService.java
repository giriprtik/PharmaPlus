package np.pharmaplus.inventory.internal;

import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockCommands.ReturnIn;
import np.pharmaplus.inventory.api.StockCommands.Transfer;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.inventory.api.TransferDtos.*;
import np.pharmaplus.inventory.api.TransferErrors;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.error.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;

/** ADR-025 T4: one person proposes, another confirms; stock moves on confirmation. */
@Service
@Transactional
class TransferDiscrepancyService {

    static final String DOC_TYPE = "TRANSFER_DISCREPANCY";
    static final String RESOLUTION_INVALID = "RESOLUTION_INVALID";
    static final String NOT_OPEN = "NOT_OPEN";
    static final String NOT_PROPOSED = "NOT_PROPOSED";
    static final String CONFIRMER_IS_PROPOSER = "CONFIRMER_IS_PROPOSER";

    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "SHORT", Set.of("FOUND", "WRITTEN_OFF"),
            "EXCESS", Set.of("ACCEPTED", "REJECTED"));

    /** The transfer facts a discrepancy needs to move stock. */
    record Where(long transferId, long toLocationId, long transitLocationId, long productId, long batchId) {}

    private final TransferDiscrepancyRepository discrepancies;
    private final StockService stock;
    private final AuditLog audit;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    TransferDiscrepancyService(TransferDiscrepancyRepository discrepancies, StockService stock, AuditLog audit,
                               JdbcTemplate jdbc, Clock clock) {
        this.discrepancies = discrepancies;
        this.stock = stock;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<DiscrepancyView> list(long toLocationId, boolean openOnly) {
        return jdbc.query(SELECT + " WHERE t.to_location_id = ?" + (openOnly ? " AND d.status <> 'RESOLVED'" : "") + " ORDER BY d.id DESC",
                TransferDiscrepancyService::row, toLocationId);
    }

    @Transactional(readOnly = true)
    public DiscrepancyView get(long toLocationId, long id) {
        return jdbc.query(SELECT + " WHERE d.id = ? AND t.to_location_id = ?", TransferDiscrepancyService::row, id, toLocationId)
                .stream().findFirst().orElseThrow(TransferDiscrepancyService::notFound);
    }

    public DiscrepancyView propose(long toLocationId, long id, ProposeRequest r) {
        TransferDiscrepancy d = lockHere(toLocationId, id, r.version());
        if (!"OPEN".equals(d.getStatus())) throw rejected(NOT_OPEN);
        String resolution = r.resolution() == null ? "" : r.resolution().strip().toUpperCase(Locale.ROOT);
        if (!ALLOWED.get(d.getKind()).contains(resolution)) throw rejected(RESOLUTION_INVALID);
        d.propose(resolution, username(), Instant.now(clock), clean(r.note()));
        discrepancies.saveAndFlush(d);
        audit.record(AuditEvent.of(AuditAction.TRANSFER_DISCREPANCY_PROPOSED).entity("TransferDiscrepancy", id)
                .after(Map.of("kind", d.getKind(), "resolution", resolution, "qty", d.getQty())));
        return get(toLocationId, id);
    }

    public DiscrepancyView confirm(long toLocationId, long id, ConfirmRequest r) {
        TransferDiscrepancy d = lockHere(toLocationId, id, r.version());
        if (!"PROPOSED".equals(d.getStatus())) throw rejected(NOT_PROPOSED);
        String me = username();
        if (me.equalsIgnoreCase(d.getProposedBy())) throw rejected(CONFIRMER_IS_PROPOSER);

        Where w = where(d.getStockTransferLineId());
        Qty qty = new Qty(d.getQty().stripTrailingZeros());
        DocRef ref = new DocRef(DOC_TYPE, id, d.getStockTransferLineId());
        stock.lockProducts(List.of(w.productId()));
        switch (d.getProposedResolution()) {
            case "FOUND" -> stock.transfer(new Transfer(w.transitLocationId(), w.toLocationId(), w.batchId(), qty, ref, "Transfer: found"));
            case "WRITTEN_OFF" -> stock.issue(new Issue(w.transitLocationId(), w.batchId(), qty, MovementType.ADJUSTMENT_OUT, ref, "Transfer: lost in transit"));
            case "ACCEPTED" -> stock.returnInto(new ReturnIn(w.toLocationId(), w.batchId(), qty, MovementType.ADJUSTMENT_IN, ref, "Transfer: extra received"));
            default -> { }                                                   // REJECTED: nothing moves
        }
        d.confirm(me, Instant.now(clock));
        discrepancies.saveAndFlush(d);
        audit.record(AuditEvent.of(AuditAction.TRANSFER_DISCREPANCY_RESOLVED).entity("TransferDiscrepancy", id)
                .after(Map.of("resolution", d.getProposedResolution(), "proposedBy", d.getProposedBy(), "qty", d.getQty())));
        return get(toLocationId, id);
    }

    // ---- internals ----

    private static final String SELECT = """
            SELECT d.id, t.id AS transfer_id, t.doc_no, f.name AS from_name, t.to_location_id, l.id AS line_id, l.product_id,
                   p.name AS product_name, l.batch_id, b.batch_no, d.kind, d.qty, d.status, d.proposed_resolution, d.proposed_by,
                   d.proposed_at, d.confirmed_by, d.confirmed_at, d.note, d.version
            FROM dbo.transfer_discrepancy d
            JOIN dbo.stock_transfer_line l ON l.id = d.stock_transfer_line_id
            JOIN dbo.stock_transfer t ON t.id = l.stock_transfer_id
            JOIN dbo.location f ON f.id = t.from_location_id
            JOIN dbo.product p ON p.id = l.product_id
            JOIN dbo.batch b ON b.id = l.batch_id""";

    private static DiscrepancyView row(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        return new DiscrepancyView(rs.getLong("id"), rs.getLong("transfer_id"), rs.getString("doc_no"), rs.getString("from_name"),
                rs.getLong("to_location_id"), rs.getLong("line_id"), rs.getLong("product_id"), rs.getString("product_name"),
                rs.getLong("batch_id"), rs.getString("batch_no"), rs.getString("kind"), rs.getBigDecimal("qty"), rs.getString("status"),
                rs.getString("proposed_resolution"), rs.getString("proposed_by"), utc(rs.getTimestamp("proposed_at")),
                rs.getString("confirmed_by"), utc(rs.getTimestamp("confirmed_at")), rs.getString("note"), rs.getLong("version"));
    }

    private Where where(long lineId) {
        return jdbc.queryForObject("""
                SELECT t.id, t.to_location_id, t.transit_location_id, l.product_id, l.batch_id
                FROM dbo.stock_transfer_line l JOIN dbo.stock_transfer t ON t.id = l.stock_transfer_id WHERE l.id = ?""",
                (rs, i) -> new Where(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getLong(5)), lineId);
    }

    private TransferDiscrepancy lockHere(long toLocationId, long id, Long version) {
        TransferDiscrepancy d = discrepancies.lockById(id).orElseThrow(TransferDiscrepancyService::notFound);
        if (where(d.getStockTransferLineId()).toLocationId() != toLocationId) throw notFound();
        if (version == null || d.getVersion() != version + 1) {             // FORCE_INCREMENT bumps as it locks (T7)
            throw new ObjectOptimisticLockingFailureException(TransferDiscrepancy.class, id);
        }
        return d;
    }

    private static BusinessException notFound() {
        return new BusinessException(TransferErrors.DISCREPANCY_NOT_FOUND, "No such discrepancy here.", Map.of());
    }

    private static BusinessException rejected(String code) {
        return new BusinessException(TransferErrors.TRANSFER_RULES_VIOLATED, "The discrepancy can't be resolved that way.",
                Map.of("violations", List.of(code), "lines", List.of(Map.of("line", 0, "code", code))));
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String username() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p) return p.getUsername();
        throw new IllegalStateException("Resolving discrepancies needs a signed-in user");
    }

    private static Instant utc(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime().toInstant(ZoneOffset.UTC);
    }
}