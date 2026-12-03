package np.pharmaplus.shared.audit;

import java.util.ArrayList;
import java.util.List;

/** For unit tests: keeps events in memory so tests can assert on them. */
public class RecordingAuditLog implements AuditLog {

    public final List<AuditEvent> events = new ArrayList<>();

    @Override public void record(AuditEvent event) { events.add(event); }
    @Override public void recordIndependently(AuditEvent event) { events.add(event); }

    public List<AuditAction> actions() {
        return events.stream().map(AuditEvent::action).toList();
    }
}