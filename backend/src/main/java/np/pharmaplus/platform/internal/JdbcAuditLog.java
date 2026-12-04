package np.pharmaplus.platform.internal;

import jakarta.servlet.http.HttpServletRequest;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditEvent.AuditActor;
import np.pharmaplus.shared.audit.AuditLog;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

/** Plain INSERTs: the table is append-only (DENY UPDATE, DELETE to pp_runtime), so no entity. */
@Component
class JdbcAuditLog implements AuditLog {

    /** One ID per HTTP request, shared by every audit row that request writes. */
    static final String CORRELATION_ATTRIBUTE = JdbcAuditLog.class.getName() + ".correlationId";

    private static final String INSERT = """
            INSERT INTO dbo.audit_log
                (actor_id, actor_name, action, entity_type, entity_id, reason, correlation_id, before_json, after_json, client_ip)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    JdbcAuditLog(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void record(AuditEvent event) {
        insert(event);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordIndependently(AuditEvent event) {
        insert(event);
    }

    private void insert(AuditEvent event) {
        AuditActor actor = event.actor() != null ? event.actor() : currentActor();
        HttpServletRequest request = currentRequest();
        jdbc.update(INSERT,
                actor == null ? null : actor.id(),
                actor == null ? "system" : actor.name(),
                event.action().name(),
                event.entityType(),
                event.entityId(),
                event.reason(),
                request == null ? null : correlationId(request),
                toJson(event.before()),
                toJson(event.after()),
                request == null ? null : request.getRemoteAddr());   // real client IP once forwarded headers are trusted
    }

    private String toJson(Map<String, Object> fields) {
        return fields.isEmpty() ? null : json.writeValueAsString(fields);
    }

    private static AuditActor currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p) {
            return new AuditActor(p.getUserId(), p.getUsername());
        }
        return null;
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
                ? attrs.getRequest() : null;
    }

    private static String correlationId(HttpServletRequest request) {
        if (request.getAttribute(CORRELATION_ATTRIBUTE) instanceof String existing) {
            return existing;
        }
        String id = UUID.randomUUID().toString();
        request.setAttribute(CORRELATION_ATTRIBUTE, id);
        return id;
    }
}