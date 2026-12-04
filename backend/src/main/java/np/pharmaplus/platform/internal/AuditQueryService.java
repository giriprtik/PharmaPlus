package np.pharmaplus.platform.internal;

import np.pharmaplus.platform.api.AuditDtos.AuditEntryView;
import np.pharmaplus.platform.api.AuditDtos.AuditPage;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.error.CommonErrors;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * Filtered, paged reads of the audit log. Only parameters are bound into the SQL; the WHERE clause is built from
 * fixed fragments, never from input. Times are UTC in the database (SYSUTCDATETIME), so they're read and bound as UTC.
 */
@Service
class AuditQueryService {

    static final int MAX_SIZE = 200;
    static final Duration DEFAULT_RANGE = Duration.ofDays(30);

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};
    private static final String COLUMNS = """
            SELECT id, occurred_at, actor_id, actor_name, action, entity_type, entity_id, reason,
                   correlation_id, client_ip, before_json, after_json
            FROM dbo.audit_log""";

    record Filter(Instant from, Instant to, AuditAction action, Long actorId, String entityType, String entityId) {}

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Clock clock;

    AuditQueryService(NamedParameterJdbcTemplate jdbc, ObjectMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    AuditPage search(Filter filter, int page, int size) {
        Instant to = filter.to() != null ? filter.to() : clock.instant();
        Instant from = filter.from() != null ? filter.from() : to.minus(DEFAULT_RANGE);
        if (from.isAfter(to)) {
            throw new BusinessException(CommonErrors.VALIDATION_FAILED, "'from' must not be after 'to'.");
        }

        StringBuilder sql = new StringBuilder(COLUMNS).append(" WHERE occurred_at >= :from AND occurred_at < :to");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("from", utc(from))
                .addValue("to", utc(to));
        if (filter.action() != null) {
            sql.append(" AND action = :action");
            params.addValue("action", filter.action().name());
        }
        if (filter.actorId() != null) {
            sql.append(" AND actor_id = :actorId");
            params.addValue("actorId", filter.actorId());
        }
        if (filter.entityType() != null) {
            sql.append(" AND entity_type = :entityType");
            params.addValue("entityType", filter.entityType());
        }
        if (filter.entityId() != null) {
            sql.append(" AND entity_id = :entityId");
            params.addValue("entityId", filter.entityId());
        }
        // id is the clustered key and grows with time: newest first without a sort on occurred_at.
        sql.append(" ORDER BY id DESC OFFSET :offset ROWS FETCH NEXT :limit ROWS ONLY");
        params.addValue("offset", (long) page * size).addValue("limit", size + 1);   // one extra row = hasMore

        List<AuditEntryView> rows = jdbc.query(sql.toString(), params, this::map);
        boolean hasMore = rows.size() > size;
        return new AuditPage(hasMore ? rows.subList(0, size) : rows, page, size, hasMore);
    }

    private AuditEntryView map(ResultSet rs, int rowNum) throws SQLException {
        return new AuditEntryView(
                rs.getLong("id"),
                rs.getObject("occurred_at", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                rs.getObject("actor_id", Long.class),
                rs.getString("actor_name"),
                rs.getString("action"),
                rs.getString("entity_type"),
                rs.getString("entity_id"),
                rs.getString("reason"),
                rs.getString("correlation_id"),
                rs.getString("client_ip"),
                parse(rs.getString("before_json")),
                parse(rs.getString("after_json")));
    }

    private Map<String, Object> parse(String value) {
        return value == null ? Map.of() : json.readValue(value, MAP);
    }

    /** DATETIME2 has no zone; ours are UTC. Binding an Instant directly could shift by the JVM's zone. */
    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}