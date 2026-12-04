package np.pharmaplus.shared.audit;

/**
 * Writes to the append-only audit log. Actor, client IP and correlation ID are filled in automatically.
 * Implemented in platform.internal; any module may depend on this interface.
 */
public interface AuditLog {

    /** Part of the caller's transaction: if the change rolls back, so does its entry. Use for changes. */
    void record(AuditEvent event);

    /** Commits on its own, even if the caller then fails. Use for failures/denials that must be kept. */
    void recordIndependently(AuditEvent event);
}