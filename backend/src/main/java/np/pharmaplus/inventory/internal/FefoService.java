package np.pharmaplus.inventory.internal;

import np.pharmaplus.catalog.api.ProductCatalog;
import np.pharmaplus.inventory.api.FefoAllocator;
import np.pharmaplus.inventory.api.InventoryErrors;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.shared.settings.Settings;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@Transactional
class FefoService implements FefoAllocator {

    private record Candidate(long batchId, String batchNo, LocalDate expiryDate, Qty available) {}

    /** Uses ix_stock_balance_product_location; same order for every caller (deadlock-free with row locks in this order). */
    private static final String CANDIDATES = """
            SELECT b.id, b.batch_no, b.expiry_date, sb.qty_on_hand - sb.qty_reserved AS available
            FROM dbo.stock_balance sb
            JOIN dbo.batch b ON b.id = sb.batch_id
            WHERE sb.location_id = ? AND sb.product_id = ?
              AND b.status = 'AVAILABLE'
              AND (b.expiry_date IS NULL OR b.expiry_date >= ?)
              AND sb.qty_on_hand - sb.qty_reserved > 0
            ORDER BY CASE WHEN b.expiry_date IS NULL THEN 1 ELSE 0 END, b.expiry_date, b.id""";

    private final JdbcTemplate jdbc;
    private final BatchRepository batches;
    private final DefaultStockService stock;
    private final ProductCatalog catalog;
    private final Settings settings;
    private final Clock clock;

    FefoService(JdbcTemplate jdbc, BatchRepository batches, DefaultStockService stock, ProductCatalog catalog,
                Settings settings, Clock clock) {
        this.jdbc = jdbc;
        this.batches = batches;
        this.stock = stock;
        this.catalog = catalog;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Plan plan(long locationId, long productId, Qty qty) {
        requireQty(qty);
        LocalDate today = today();
        int nearMonths = settings.intValue(SettingKey.INVENTORY_NEAR_EXPIRY_MONTHS);
        List<Line> lines = new ArrayList<>();
        Qty remaining = qty;
        for (Candidate c : candidates(locationId, productId, today)) {
            if (remaining.isZero()) break;
            Qty take = c.available().min(remaining);
            lines.add(line(c, take, today, nearMonths));
            remaining = remaining.minus(take);
        }
        return new Plan(qty, qty.minus(remaining), List.copyOf(lines));
    }

    @Override
    public List<Line> issue(long locationId, long productId, Qty qty, DocRef doc, String reason) {
        requireQty(qty);
        catalog.facts(productId).orElseThrow(() -> new BusinessException(InventoryErrors.REFERENCE_NOT_FOUND,
                "The referenced record doesn't exist.", Map.of("field", "productId")));
        LocalDate today = today();
        int nearMonths = settings.intValue(SettingKey.INVENTORY_NEAR_EXPIRY_MONTHS);

        List<Line> lines = new ArrayList<>();
        Qty remaining = qty;
        for (Candidate c : candidates(locationId, productId, today)) {    // unlocked snapshot, FEFO order
            if (remaining.isZero()) break;
            Batch batch = batches.findById(c.batchId()).orElseThrow();
            Qty taken = stock.takeUpTo(locationId, batch, remaining, doc, reason);   // locks, re-reads, takes
            if (!taken.isZero()) {
                lines.add(line(c, taken, today, nearMonths));
                remaining = remaining.minus(taken);
            }
        }
        if (!remaining.isZero()) {      // all or nothing: the exception rolls back every movement above
            throw new BusinessException(InventoryErrors.INSUFFICIENT_STOCK, "Not enough stock.",
                    Map.of("available", qty.minus(remaining).toString(), "requested", qty.toString()));
        }
        return List.copyOf(lines);
    }

    private List<Candidate> candidates(long locationId, long productId, LocalDate today) {
        return jdbc.query(CANDIDATES, (rs, i) -> {
            Date expiry = rs.getDate(3);
            BigDecimal available = rs.getBigDecimal(4);
            return new Candidate(rs.getLong(1), rs.getString(2), expiry == null ? null : expiry.toLocalDate(),
                    new Qty(available));
        }, locationId, productId, Date.valueOf(today));
    }

    private static Line line(Candidate c, Qty qty, LocalDate today, int nearMonths) {
        return new Line(c.batchId(), c.batchNo(), c.expiryDate(), Expiry.state(c.expiryDate(), today, nearMonths), qty);
    }

    private static void requireQty(Qty qty) {
        if (qty == null || qty.isZero()) {
            throw new BusinessException(InventoryErrors.INVENTORY_RULES_VIOLATED, "The stock movement breaks a rule.",
                    Map.of("violations", List.of(DefaultStockService.QTY_REQUIRED)));
        }
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(DefaultStockService.NEPAL));
    }
}