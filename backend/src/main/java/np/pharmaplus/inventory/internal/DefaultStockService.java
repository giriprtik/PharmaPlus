package np.pharmaplus.inventory.internal;

import np.pharmaplus.catalog.api.ProductCatalog;
import np.pharmaplus.catalog.api.ProductCatalog.ProductFacts;
import np.pharmaplus.inventory.api.ExpiryState;
import np.pharmaplus.inventory.api.InventoryErrors;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockCommands.Result;
import np.pharmaplus.inventory.api.StockCommands.ReturnIn;
import np.pharmaplus.inventory.api.StockCommands.Transfer;
import np.pharmaplus.inventory.api.StockCommands.TransferResult;
import np.pharmaplus.inventory.api.StockCommands.Valuation;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.error.BusinessException;

import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static np.pharmaplus.inventory.api.MovementType.*;

/** ADR-021 S2–S7. Lock → check → change balance → append ledger, all in one transaction. */
@Service
@Transactional
class DefaultStockService implements StockService {

    static final ZoneId NEPAL = ZoneId.of("Asia/Kathmandu");

    static final String MOVEMENT_TYPE_INVALID = "MOVEMENT_TYPE_INVALID";
    static final String QTY_REQUIRED = "QTY_REQUIRED";
    static final String PRODUCT_INACTIVE = "PRODUCT_INACTIVE";
    static final String BATCH_NOT_ISSUABLE = "BATCH_NOT_ISSUABLE";
    static final String SAME_LOCATION = "SAME_LOCATION";
    static final String UNIT_COST_INVALID = "UNIT_COST_INVALID";
    static final String MRP_INVALID = "MRP_INVALID";
    static final String MRP_MISMATCH = "MRP_MISMATCH";

    private static final Set<MovementType> RECEIVE_TYPES = EnumSet.of(OPENING, RECEIPT, ADJUSTMENT_IN);
    private static final Set<MovementType> ISSUE_TYPES = EnumSet.of(ISSUE, ADJUSTMENT_OUT, SUPPLIER_RETURN);
    private static final Set<MovementType> RETURN_IN_TYPES = EnumSet.of(MovementType.CUSTOMER_RETURN, MovementType.ADJUSTMENT_IN);
    
    private final BatchRepository batches;
    private final StockBalanceRepository balances;
    private final StockLedgerRepository ledger;
    private final ProductCatalog catalog;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    DefaultStockService(BatchRepository batches, StockBalanceRepository balances, StockLedgerRepository ledger,
                        ProductCatalog catalog, JdbcTemplate jdbc, Clock clock) {
        this.batches = batches;
        this.balances = balances;
        this.ledger = ledger;
        this.catalog = catalog;
        this.jdbc = jdbc;
        this.clock = clock;
    }

        @Override
    public Result receive(Receive c) {
        return receive(c, null);
    }

    @Override
    public Result receive(Receive c, Valuation valuation) {
        List<String> violations = new ArrayList<>();
        if (!RECEIVE_TYPES.contains(c.type())) violations.add(MOVEMENT_TYPE_INVALID);
        if (c.qty() == null || c.qty().isZero()) violations.add(QTY_REQUIRED);
        ProductFacts product = catalog.facts(c.productId()).orElseThrow(() -> missing("productId"));
        requireLocation(c.locationId());
        lockProductStock(c.productId());
        if (!product.active()) violations.add(PRODUCT_INACTIVE);

        String batchNo = BatchRules.normalizeBatchNo(c.batchNo());
        Batch existing = batchNo == null ? null
                : batches.lockId(c.productId(), batchNo).flatMap(batches::findById).orElse(null);
        violations.addAll(BatchRules.violations(
                new BatchRules.ProductFacts(product.kind(), product.expiryTracked()),
                new BatchRules.BatchInput(batchNo, c.mfgDate(), c.expiryDate()),
                existing != null, existing == null ? null : existing.getExpiryDate()));
        if (valuation != null) {
            if (valuation.unitCost() != null && valuation.unitCost().signum() < 0) violations.add(UNIT_COST_INVALID);
            if (valuation.mrp() != null && valuation.mrp().signum() < 0) violations.add(MRP_INVALID);
            // P5: one label price per batch, like one expiry (S6)
            if (existing != null && valuation.mrp() != null && existing.getMrp() != null
                    && existing.getMrp().compareTo(valuation.mrp()) != 0) violations.add(MRP_MISMATCH);
        }
        reject(violations);

        Batch batch = existing != null ? existing : newBatch(c, batchNo);
        BigDecimal rowCost = batch.getUnitCost();
        if (valuation != null) {
            revalue(batch, c.qty(), valuation);
            if (valuation.unitCost() != null) rowCost = valuation.unitCost();
        }
        StockBalance balance = lockBalance(c.locationId(), batch);
        Qty after = balance.add(c.qty());
        balances.save(balance);
        append(balance, c.type(), c.qty(), after, c.doc(), c.reason(), rowCost);
        return new Result(batch.getId(), batch.getBatchNo(), after);
    }

    /**
     * P5: weighted average over the batch's stock at every location, read BEFORE this receipt is added. Runs under the
     * product lock, so no concurrent receipt or transfer changes it. Unknown old cost or no stock: the new cost replaces it.
     */
    private void revalue(Batch batch, Qty received, Valuation v) {
        if (v.unitCost() != null) {
            BigDecimal onHand = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(qty_on_hand), 0) FROM dbo.stock_balance WHERE batch_id = ?",
                    BigDecimal.class, batch.getId());
            BigDecimal old = batch.getUnitCost();
            BigDecimal cost = old == null || onHand.signum() == 0 ? v.unitCost()
                    : old.multiply(onHand).add(v.unitCost().multiply(received.value()))
                         .divide(onHand.add(received.value()), 4, RoundingMode.HALF_UP);
            batch.revalue(cost);
        }
        if (v.mrp() != null && batch.getMrp() == null) batch.setMrp(v.mrp());
        batches.save(batch);
    }

    @Override
    public Result issue(Issue c) {
        List<String> violations = new ArrayList<>();
        if (!ISSUE_TYPES.contains(c.type())) violations.add(MOVEMENT_TYPE_INVALID);
        if (c.qty() == null || c.qty().isZero()) violations.add(QTY_REQUIRED);
        Batch batch = loadBatch(c.batchId());
        requireLocation(c.locationId());
        // Sales and consumption only from good stock; ADJUSTMENT_OUT may remove anything (e.g. expired write-off).
        if (c.type() == ISSUE && (!batch.getStatus().allowsIssue()
                || Expiry.state(batch.getExpiryDate(), today(), 0) == ExpiryState.EXPIRED)) {
            violations.add(BATCH_NOT_ISSUABLE);
        }
        reject(violations);

        StockBalance balance = lockBalance(c.locationId(), batch);
        requireAvailable(balance, c.qty());
        Qty after = balance.remove(c.qty());
        balances.save(balance);
        append(balance, c.type(), c.qty(), after, c.doc(), c.reason(), batch.getUnitCost());
        return new Result(batch.getId(), batch.getBatchNo(), after);
    }

    @Override
    public Result returnInto(ReturnIn c) {
        List<String> violations = new ArrayList<>();
        if (!RETURN_IN_TYPES.contains(c.type())) violations.add(MOVEMENT_TYPE_INVALID);
        if (c.qty() == null || !c.qty().isPositive()) violations.add(QTY_REQUIRED);
        Batch batch = loadBatch(c.batchId());
        requireLocation(c.locationId());
        reject(violations);

        lockProductStock(batch.getProductId());     // the balance row may be new (first time in quarantine), as in receive
        StockBalance balance = lockBalance(c.locationId(), batch);
        Qty after = balance.add(c.qty());
        balances.save(balance);
        append(balance, c.type(), c.qty(), after, c.doc(), c.reason(), batch.getUnitCost());
        return new Result(batch.getId(), batch.getBatchNo(), after);
    }

    /**
     * For FEFO: lock the balance, take min(wanted, what is really available after the lock), append an ISSUE.
     * Returns what was taken (zero if another counter emptied it meanwhile).
     */
    Qty takeUpTo(long locationId, Batch batch, Qty wanted, DocRef doc, String reason) {
        StockBalance balance = lockBalance(locationId, batch);
        Qty taken = balance.available().min(wanted);
        if (taken.isZero()) return taken;
        Qty after = balance.remove(taken);
        balances.save(balance);
        append(balance, ISSUE, taken, after, doc, reason, batch.getUnitCost());
        return taken;
    }
    
    /**
     * For multi-line documents: take every product lock first, in id order, so two documents touching the same products
     * can't deadlock (S5). receive() takes the same lock again; sp_getapplock is re-entrant within a transaction.
     */
    @Override
    public void lockProducts(Collection<Long> productIds) {
        productIds.stream().distinct().sorted().forEach(this::lockProductStock);
    }

    @Override
    public TransferResult transfer(Transfer c) {
        List<String> violations = new ArrayList<>();
        if (c.qty() == null || c.qty().isZero()) violations.add(QTY_REQUIRED);
        if (c.fromLocationId() == c.toLocationId()) violations.add(SAME_LOCATION);
        requireLocation(c.fromLocationId());
        requireLocation(c.toLocationId());

        // Product lock FIRST, before any row lock (S5). Plain read: a batch's product never changes.
        // Unknown batch → no lock here; loadBatch below throws BATCH_NOT_FOUND as before.
        batches.findById(c.batchId()).ifPresent(b -> lockProductStock(b.getProductId()));
        Batch batch = loadBatch(c.batchId());
        reject(violations);

        // Lock both rows in a fixed order (location id), so two opposite transfers can't deadlock (S5).
        long firstId = Math.min(c.fromLocationId(), c.toLocationId());
        StockBalance first = lockBalance(firstId, batch);
        StockBalance second = lockBalance(Math.max(c.fromLocationId(), c.toLocationId()), batch);
        StockBalance from = firstId == c.fromLocationId() ? first : second;
        StockBalance to = from == first ? second : first;

        requireAvailable(from, c.qty());
        Qty fromAfter = from.remove(c.qty());
        Qty toAfter = to.add(c.qty());
        balances.save(from);
        balances.save(to);
        append(from, TRANSFER_OUT, c.qty(), fromAfter, c.doc(), c.reason(), batch.getUnitCost());
        append(to, TRANSFER_IN, c.qty(), toAfter, c.doc(), c.reason(), batch.getUnitCost());
        return new TransferResult(batch.getId(), fromAfter, toAfter);
    }

    /**
     * Serializes every movement that may INSERT a batch or balance row for this product (ADR-021 S5). Taken first,
     * before any row lock. Key-range locks (HOLDLOCK on a missing key) followed by inserts into that range deadlock
     * between two first receipts. Issues never insert, so they don't take it. Released at commit/rollback.
     */
    private void lockProductStock(long productId) {
        Integer rc = jdbc.queryForObject("""
                SET NOCOUNT ON;
                DECLARE @rc INT, @touch BIGINT;
                SELECT TOP (1) @touch = id FROM dbo.product WHERE id = ?;   -- opens the implicit transaction (else rc -999)
                EXEC @rc = sp_getapplock @Resource = ?, @LockMode = 'Exclusive', @LockOwner = 'Transaction',
                                         @LockTimeout = 10000;
                SELECT @rc;""", Integer.class, productId, "inventory.product:" + productId);
        if (rc == null || rc < 0) {
            throw new CannotAcquireLockException("Could not lock stock for product " + productId + " (sp_getapplock rc=" + rc + ")");
        }
    }

    // ---- internals ----

    private Batch newBatch(Receive c, String batchNo) {
        if (batchNo != null) {
            return batches.save(new Batch(c.productId(), batchNo, false, c.mfgDate(), c.expiryDate()));
        }
        LocalDate today = today();
        long existing = batches.lockCountWithPrefix(c.productId(), AutoBatchNumber.prefix(today));
        return batches.save(new Batch(c.productId(), AutoBatchNumber.of(today, (int) existing + 1), true,
                c.mfgDate(), c.expiryDate()));
    }

    /** Locked existing row, or a new zero row (created once: the gap is locked). */
    private StockBalance lockBalance(long locationId, Batch batch) {
        return balances.lockId(locationId, batch.getId())
                .flatMap(balances::findById)
                .orElseGet(() -> balances.save(new StockBalance(locationId, batch.getId(), batch.getProductId())));
    }

    private void requireAvailable(StockBalance balance, Qty requested) {
        Qty available = balance.available();
        if (available.isLessThan(requested)) {
            throw new BusinessException(InventoryErrors.INSUFFICIENT_STOCK, "Not enough stock.",
                    Map.of("available", available.toString(), "requested", requested.toString()));
        }
    }

    private void append(StockBalance balance, MovementType type, Qty qty, Qty after, DocRef doc, String reason,
        BigDecimal unitCost) {
        DocRef ref = doc == null ? DocRef.of("MANUAL") : doc;
        ledger.save(new StockLedgerEntry(balance, type, qty, after, ref.docType(), ref.docId(), ref.docLineId(), reason,
        unitCost));
    }

    private Batch loadBatch(long batchId) {
        return batches.findById(batchId).orElseThrow(() -> new BusinessException(InventoryErrors.BATCH_NOT_FOUND,
                "No such batch.", Map.of("batchId", String.valueOf(batchId))));
    }

    /** F81: replace with an organization.api lookup (and an "active" check) once one exists. */
    private void requireLocation(long locationId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM dbo.location WHERE id = ?", Integer.class, locationId);
        if (count == null || count == 0) throw missing("locationId");
    }

    private static BusinessException missing(String field) {
        return new BusinessException(InventoryErrors.REFERENCE_NOT_FOUND, "The referenced record doesn't exist.",
                Map.of("field", field));
    }

    private static void reject(List<String> violations) {
        if (!violations.isEmpty()) {
            throw new BusinessException(InventoryErrors.INVENTORY_RULES_VIOLATED, "The stock movement breaks a rule.",
                    Map.of("violations", List.copyOf(violations)));
        }
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(NEPAL));
    }
}