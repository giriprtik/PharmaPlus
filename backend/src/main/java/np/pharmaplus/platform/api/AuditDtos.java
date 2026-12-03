package np.pharmaplus.platform.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AuditDtos {

    private AuditDtos() {}

    public record AuditEntryView(long id, Instant occurredAt, Long actorId, String actorName, String action,
                                 String entityType, String entityId, String reason, String correlationId,
                                 String clientIp, Map<String, Object> before, Map<String, Object> after) {}

    /** hasMore instead of a total: counting a large append-only table on every page is slow. */
    public record AuditPage(List<AuditEntryView> items, int page, int size, boolean hasMore) {}
}