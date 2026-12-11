package np.pharmaplus.inventory.internal;

import np.pharmaplus.shared.text.SearchText;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.inventory.api.BatchStatus;
import np.pharmaplus.inventory.api.InventoryDtos.BatchRow;
import np.pharmaplus.inventory.api.InventoryDtos.CardRow;
import np.pharmaplus.inventory.api.InventoryDtos.ExpiringRow;
import np.pharmaplus.inventory.api.InventoryDtos.LocationOption;
import np.pharmaplus.inventory.api.InventoryDtos.PageView;
import np.pharmaplus.inventory.api.InventoryDtos.StockRow;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.shared.settings.Settings;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Read models for the stock screens (ADR-021 S13: read-only joins to product/unit for names). */
@Service
@Transactional(readOnly = true)
class StockQueryService {

    static final int MAX_PAGE_SIZE = 100;

    private final JdbcTemplate jdbc;
    private final Settings settings;
    private final Clock clock;

    StockQueryService(JdbcTemplate jdbc, Settings settings, Clock clock) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.clock = clock;
    }

    /** Products with stock here, by name. q = code / name / local name contains (wildcards literal). */
    PageView<StockRow> stock(long locationId, String q, int page, int size) {
        List<Object> args = new ArrayList<>(List.of(locationId));
        String filter = "";
        String pattern = SearchText.contains(q);
        if (pattern != null) {
            filter = " WHERE p.name LIKE ? ESCAPE '!' OR p.local_name LIKE ? ESCAPE '!' OR p.code LIKE ? ESCAPE '!'";
            args.addAll(List.of(pattern, pattern, pattern));
        }
        String from = """
                FROM (SELECT sb.product_id, SUM(sb.qty_on_hand) AS on_hand, SUM(sb.qty_on_hand - sb.qty_reserved) AS available,
                             COUNT(*) AS batches, MIN(b.expiry_date) AS nearest_expiry
                      FROM dbo.stock_balance sb JOIN dbo.batch b ON b.id = sb.batch_id
                      WHERE sb.location_id = ? AND sb.qty_on_hand > 0
                      GROUP BY sb.product_id) s
                JOIN dbo.product p ON p.id = s.product_id
                JOIN dbo.unit_of_measure u ON u.id = p.base_unit_id""" + filter;

        long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, args.toArray());
        LocalDate today = today();
        int nearMonths = nearMonths();
        int pageSize = pageSize(size);
        List<StockRow> rows = jdbc.query("""
                SELECT s.product_id, p.code, p.name, p.local_name, u.code AS unit_code,
                       s.on_hand, s.available, s.batches, s.nearest_expiry
                """ + from + " ORDER BY p.name, p.id OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, i) -> {
                    LocalDate nearest = date(rs, "nearest_expiry");
                    return new StockRow(rs.getLong("product_id"), rs.getString("code"), rs.getString("name"),
                            rs.getString("local_name"), rs.getString("unit_code"), rs.getBigDecimal("on_hand"),
                            rs.getBigDecimal("available"), rs.getInt("batches"), nearest,
                            Expiry.state(nearest, today, nearMonths));
                }, withPage(args, page, pageSize));
        return new PageView<>(rows, Math.max(page, 0), pageSize, total);
    }

    /** A product's batches here with stock, FEFO order. */
    List<BatchRow> batches(long locationId, long productId) {
        LocalDate today = today();
        int nearMonths = nearMonths();
        return jdbc.query("""
                SELECT b.id, b.batch_no, b.is_auto_number, b.mfg_date, b.expiry_date, b.status,
                       sb.qty_on_hand, sb.qty_on_hand - sb.qty_reserved AS available
                FROM dbo.stock_balance sb JOIN dbo.batch b ON b.id = sb.batch_id
                WHERE sb.location_id = ? AND sb.product_id = ? AND sb.qty_on_hand > 0
                ORDER BY CASE WHEN b.expiry_date IS NULL THEN 1 ELSE 0 END, b.expiry_date, b.id""",
                (rs, i) -> {
                    LocalDate expiry = date(rs, "expiry_date");
                    return new BatchRow(rs.getLong("id"), rs.getString("batch_no"), rs.getBoolean("is_auto_number"),
                            date(rs, "mfg_date"), expiry, Expiry.state(expiry, today, nearMonths),
                            BatchStatus.valueOf(rs.getString("status")), rs.getBigDecimal("qty_on_hand"),
                            rs.getBigDecimal("available"));
                }, locationId, productId);
    }

    /** Expired and near-expiry batches with stock here, soonest first (the setting decides "near"). */
    PageView<ExpiringRow> nearExpiry(long locationId, int page, int size) {
        LocalDate today = today();
        int nearMonths = nearMonths();
        String from = """
                FROM dbo.stock_balance sb
                JOIN dbo.batch b ON b.id = sb.batch_id
                JOIN dbo.product p ON p.id = sb.product_id
                JOIN dbo.unit_of_measure u ON u.id = p.base_unit_id
                WHERE sb.location_id = ? AND sb.qty_on_hand > 0
                  AND b.expiry_date IS NOT NULL AND b.expiry_date <= ?""";
        List<Object> args = List.of(locationId, Date.valueOf(today.plusMonths(nearMonths)));
        long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, args.toArray());
        int pageSize = pageSize(size);
        List<ExpiringRow> rows = jdbc.query("""
                SELECT b.id, b.batch_no, b.expiry_date, b.status, sb.product_id, p.code, p.name, u.code AS unit_code,
                       sb.qty_on_hand
                """ + from + " ORDER BY b.expiry_date, p.name, b.id OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, i) -> {
                    LocalDate expiry = date(rs, "expiry_date");
                    return new ExpiringRow(rs.getLong("id"), rs.getString("batch_no"), expiry,
                            Expiry.state(expiry, today, nearMonths), BatchStatus.valueOf(rs.getString("status")),
                            rs.getLong("product_id"), rs.getString("code"), rs.getString("name"),
                            rs.getString("unit_code"), rs.getBigDecimal("qty_on_hand"));
                }, withPage(args, page, pageSize));
        return new PageView<>(rows, Math.max(page, 0), pageSize, total);
    }

    /** Stock card: every movement of a product here, newest first. */
    PageView<CardRow> card(long locationId, long productId, int page, int size) {
        String from = """
                FROM dbo.stock_ledger l JOIN dbo.batch b ON b.id = l.batch_id
                WHERE l.location_id = ? AND l.product_id = ?""";
        List<Object> args = List.of(locationId, productId);
        long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, args.toArray());
        int pageSize = pageSize(size);
        List<CardRow> rows = jdbc.query("""
                SELECT l.id, l.created_at, l.created_by, l.movement_type, b.batch_no, l.qty_in, l.qty_out,
                       l.balance_after, l.doc_type, l.doc_id, l.reason
                """ + from + " ORDER BY l.id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, i) -> new CardRow(rs.getLong("id"),
                        rs.getObject("created_at", LocalDateTime.class).toInstant(ZoneOffset.UTC),   // stored in UTC
                        rs.getString("created_by"), MovementType.valueOf(rs.getString("movement_type")),
                        rs.getString("batch_no"), rs.getBigDecimal("qty_in"), rs.getBigDecimal("qty_out"),
                        rs.getBigDecimal("balance_after"), rs.getString("doc_type"),
                        (Long) rs.getObject("doc_id", Long.class), rs.getString("reason")),
                withPage(args, page, pageSize));
        return new PageView<>(rows, Math.max(page, 0), pageSize, total);
    }

    /** Active locations the given inventory.read scopes cover: GLOBAL all; company/branch/location their own. */
    List<LocationOption> locations(Set<AccessScope> scopes) {
        var params = new MapSqlParameterSource();
        List<String> covers = new ArrayList<>();
        if (!scopes.contains(AccessScope.global())) {
            addScope(scopes, AccessScope.Level.COMPANY, "c.id", "companies", covers, params);
            addScope(scopes, AccessScope.Level.BRANCH, "b.id", "branches", covers, params);
            addScope(scopes, AccessScope.Level.LOCATION, "l.id", "locations", covers, params);
            if (covers.isEmpty()) return List.of();
        }
        String filter = covers.isEmpty() ? "" : " AND (" + String.join(" OR ", covers) + ")";
        return new NamedParameterJdbcTemplate(jdbc).query("""
                SELECT l.id, l.code, l.name, l.location_type, l.allows_sale, b.id AS branch_id, b.name AS branch_name,
                       c.id AS company_id, c.name AS company_name
                FROM dbo.location l
                JOIN dbo.branch b ON b.id = l.branch_id
                JOIN dbo.company c ON c.id = b.company_id
                WHERE l.is_active = 1 AND b.is_active = 1 AND c.is_active = 1""" + filter + """

                ORDER BY c.name, b.name, l.name, l.id""", params,
                (rs, i) -> new LocationOption(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        rs.getString("location_type"), rs.getLong("branch_id"), rs.getString("branch_name"),
                        rs.getLong("company_id"), rs.getString("company_name"), rs.getBoolean("allows_sale")));
    }

    private static void addScope(Set<AccessScope> scopes, AccessScope.Level level, String column, String name,
                                 List<String> covers, MapSqlParameterSource params) {
        List<Long> ids = scopes.stream().filter(s -> s.level() == level).map(AccessScope::id).toList();
        if (ids.isEmpty()) return;                    // "IN ()" isn't valid SQL
        covers.add(column + " IN (:" + name + ")");
        params.addValue(name, ids);
    }

    // ---- helpers ----

    private static Object[] withPage(List<Object> args, int page, int pageSize) {
        List<Object> all = new ArrayList<>(args);
        all.add(Math.max(page, 0) * pageSize);
        all.add(pageSize);
        return all.toArray();
    }

    private static int pageSize(int size) {
        return Math.clamp(size, 1, MAX_PAGE_SIZE);
    }

    /** LIKE "contains" with '!' as escape; SQL Server's %, _ and [ match literally (as in the catalogue). */
    private static String contains(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String text = raw.strip();
        if (text.length() > 100) text = text.substring(0, 100);
        return "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_").replace("[", "![") + "%";
    }

    private static LocalDate date(ResultSet rs, String column) throws SQLException {
        Date d = rs.getDate(column);
        return d == null ? null : d.toLocalDate();
    }

    private int nearMonths() {
        return settings.intValue(SettingKey.INVENTORY_NEAR_EXPIRY_MONTHS);
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(DefaultStockService.NEPAL));
    }
}