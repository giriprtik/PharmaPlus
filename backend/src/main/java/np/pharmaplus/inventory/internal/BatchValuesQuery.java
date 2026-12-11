package np.pharmaplus.inventory.internal;

import np.pharmaplus.inventory.api.BatchValues;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.util.*;

@Service
@Transactional(readOnly = true)
class BatchValuesQuery implements BatchValues {

    private final NamedParameterJdbcTemplate jdbc;

    BatchValuesQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<Long, Value> of(Collection<Long> batchIds) {
        Map<Long, Value> out = new HashMap<>();
        if (batchIds.isEmpty()) return out;
        jdbc.query("SELECT id, batch_no, expiry_date, unit_cost, mrp FROM dbo.batch WHERE id IN (:ids)",
                Map.of("ids", new HashSet<>(batchIds)), rs -> {
                    Date expiry = rs.getDate("expiry_date");
                    out.put(rs.getLong("id"), new Value(rs.getLong("id"), rs.getString("batch_no"),
                            expiry == null ? null : expiry.toLocalDate(), rs.getBigDecimal("unit_cost"), rs.getBigDecimal("mrp")));
                });
        return out;
    }
}