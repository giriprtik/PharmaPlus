package np.pharmaplus.inventory.internal;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * T5: a requisition's status follows from what non-cancelled transfers carry. Shared by the requisition service
 * (after filling) and the transfer service (after a carrying transfer is cancelled) — no cycle between the two.
 * Writes with JDBC and bumps the version, so an open screen reloads.
 */
@Component
class RequisitionStatusRefresher {

    private final JdbcTemplate jdbc;

    RequisitionStatusRefresher(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void refresh(long requisitionId) {
        List<BigDecimal> requested = new ArrayList<>();
        List<BigDecimal> carried = new ArrayList<>();
        jdbc.query("""
                SELECT rl.base_qty,
                       COALESCE((SELECT SUM(tl.qty) FROM dbo.stock_transfer_line tl JOIN dbo.stock_transfer t ON t.id = tl.stock_transfer_id
                                 WHERE tl.stock_requisition_line_id = rl.id AND t.status <> 'CANCELLED'), 0) AS carried
                FROM dbo.stock_requisition_line rl WHERE rl.stock_requisition_id = ? ORDER BY rl.line_no""", rs -> {
            requested.add(rs.getBigDecimal("base_qty"));
            carried.add(rs.getBigDecimal("carried"));
        }, requisitionId);
        if (requested.isEmpty()) return;
        String status = TransferMath.requisitionStatus(requested, carried).name();
        jdbc.update("""
                UPDATE dbo.stock_requisition SET status = ?, version = version + 1, updated_at = SYSUTCDATETIME()
                WHERE id = ? AND status <> 'CANCELLED' AND status <> ?""", status, requisitionId, status);
    }
}