package np.pharmaplus.platform.internal;

import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The audit writer itself: fields, actor, and transaction behaviour of record vs recordIndependently. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditLogIntegrationTest extends AbstractIntegrationTest {

    @Autowired AuditLog audit;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    @AfterEach
    void clearUser() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void writesTheEntryWithItsFields() {
        String id = unique("audit-");

        audit.record(AuditEvent.of(AuditAction.SETTING_CHANGED).entity("Setting", id).reason("test")
                .before(Map.of("value", "5")).after(Map.of("value", "6")).actor(7L, "ramesh.admin"));

        Map<String, Object> row = row(id);
        assertThat(row).containsEntry("action", "SETTING_CHANGED").containsEntry("entity_type", "Setting")
                .containsEntry("actor_id", 7L).containsEntry("actor_name", "ramesh.admin").containsEntry("reason", "test");
        assertThat((String) row.get("after_json")).contains("\"value\"").contains("6");
        assertThat(row.get("occurred_at")).isNotNull();
    }

    @Test
    void actorDefaultsToTheSignedInUser() {
        var principal = new PharmaUserPrincipal(42L, "sita", "Sita", null, true, false, false, Map.of());
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        String id = unique("audit-");

        audit.record(AuditEvent.of(AuditAction.USER_UNLOCKED).entity("AppUser", id));

        assertThat(row(id)).containsEntry("actor_id", 42L).containsEntry("actor_name", "sita");
    }

    @Test
    void withoutAUserTheActorIsSystem() {
        String id = unique("audit-");

        audit.record(AuditEvent.of(AuditAction.SETTING_RESET).entity("Setting", id));

        assertThat(row(id)).containsEntry("actor_name", "system");
        assertThat(row(id).get("actor_id")).isNull();
    }

    @Test
    void recordRollsBackWithTheCaller() {
        String id = unique("audit-");

        tx.executeWithoutResult(status -> {
            audit.record(AuditEvent.of(AuditAction.ROLE_GRANTED).entity("AppUser", id));
            status.setRollbackOnly();
        });

        assertThat(count(id)).isZero();
    }

    @Test
    void recordIndependentlySurvivesTheCallersRollback() {
        String id = unique("audit-");

        tx.executeWithoutResult(status -> {
            audit.recordIndependently(AuditEvent.of(AuditAction.LOGIN_FAILED).entity("AppUser", id));
            status.setRollbackOnly();
        });

        assertThat(count(id)).isOne();
    }

    private Map<String, Object> row(String entityId) {
        return jdbc.queryForMap("SELECT * FROM dbo.audit_log WHERE entity_id = ?", entityId);
    }

    private int count(String entityId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM dbo.audit_log WHERE entity_id = ?", Integer.class, entityId);
    }
}