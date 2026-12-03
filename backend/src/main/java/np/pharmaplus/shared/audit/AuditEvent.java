package np.pharmaplus.shared.audit;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One audit entry. Build with {@code AuditEvent.of(action).entity(...).before(...).after(...)}.
 * before/after hold only the fields that matter, never whole objects: keys that look like secrets are refused.
 */
public record AuditEvent(AuditAction action, String entityType, String entityId, String reason,
                         Map<String, Object> before, Map<String, Object> after, AuditActor actor) {

    public static final int MAX_REASON = 500;
    public static final int MAX_ENTITY_TYPE = 60;
    public static final int MAX_ENTITY_ID = 64;

    /** A programming error, caught by tests: secrets must never reach the audit log. */
    private static final Pattern SENSITIVE_KEY = Pattern.compile("(?i).*(password|hash|secret|token|session|cookie|otp).*");

    public AuditEvent {
        Objects.requireNonNull(action, "action");
        if (entityType != null && entityType.length() > MAX_ENTITY_TYPE) {
            throw new IllegalArgumentException("entityType longer than " + MAX_ENTITY_TYPE);
        }
        if (entityId != null && entityId.length() > MAX_ENTITY_ID) {
            throw new IllegalArgumentException("entityId longer than " + MAX_ENTITY_ID);
        }
        if (reason != null && reason.length() > MAX_REASON) {
            reason = reason.substring(0, MAX_REASON - 1) + "…";
        }
        before = checked(before);
        after = checked(after);
    }

    public static AuditEvent of(AuditAction action) {
        return new AuditEvent(action, null, null, null, Map.of(), Map.of(), null);
    }

    public AuditEvent entity(String type, Object id) {
        return new AuditEvent(action, type, id == null ? null : String.valueOf(id), reason, before, after, actor);
    }

    public AuditEvent reason(String text) {
        return new AuditEvent(action, entityType, entityId, text, before, after, actor);
    }

    public AuditEvent before(Map<String, ?> fields) {
        return new AuditEvent(action, entityType, entityId, reason, copy(fields), after, actor);
    }

    public AuditEvent after(Map<String, ?> fields) {
        return new AuditEvent(action, entityType, entityId, reason, before, copy(fields), actor);
    }

    /** Only where nobody is signed in yet (login). Otherwise the actor comes from the current user. */
    public AuditEvent actor(Long id, String name) {
        return new AuditEvent(action, entityType, entityId, reason, before, after, new AuditActor(id, name));
    }

    private static Map<String, Object> copy(Map<String, ?> fields) {
        return fields == null ? Map.of() : new LinkedHashMap<>(fields);   // allows null values ("email": null)
    }

    private static Map<String, Object> checked(Map<String, Object> fields) {
        if (fields == null || fields.isEmpty()) {
            return Map.of();
        }
        for (String key : fields.keySet()) {
            if (SENSITIVE_KEY.matcher(key).matches()) {
                throw new IllegalArgumentException("Audit field '" + key + "' looks like a secret");
            }
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    public record AuditActor(Long id, String name) {}
}