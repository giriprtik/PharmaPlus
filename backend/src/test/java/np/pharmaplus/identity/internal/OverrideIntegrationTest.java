package np.pharmaplus.identity.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.OverrideAction;
import np.pharmaplus.identity.api.OverrideApprovals;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** ADR-016 D3: supervisor override, end to end. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OverrideIntegrationTest extends AbstractIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String SUPERVISOR_PASSWORD = "Supervisor-Pass-1";

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired AppUserRepository users;
    @Autowired RoleRepository roles;
    @Autowired UserRoleScopeRepository grants;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired OverrideApprovals overrideApprovals;

    /** company → branch → location, a cashier there, a branch manager (supervisor) for that branch. */
    private record Counter(long branchId, long locationId, AppUser cashier, String cashierSession, AppUser supervisor) { }

    @Test
    void supervisorApproves_andTheApprovalRecordsBothPeople() throws Exception {
        Counter c = counter();

        HttpResponse<String> response = approve(c, "VOID_BILL", "bill:1", c.supervisor().getUsername(), SUPERVISOR_PASSWORD);

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat((String) JsonPath.read(response.body(), "$.approvalToken")).hasSizeGreaterThan(40);
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT requested_by_id, approved_by_id, token_hash FROM override_approval WHERE target_ref = 'bill:1' AND location_id = ?",
                c.locationId());
        assertThat(((Number) row.get("requested_by_id")).longValue()).isEqualTo(c.cashier().getId());
        assertThat(((Number) row.get("approved_by_id")).longValue()).isEqualTo(c.supervisor().getId());
        assertThat((String) row.get("token_hash")).isNotEqualTo(JsonPath.read(response.body(), "$.approvalToken"));
        String token = JsonPath.read(response.body(), "$.approvalToken");
        Map<String, Object> approved = lastAudit("OVERRIDE_APPROVED", "bill:1");
        assertThat(approved.get("actor_name")).isEqualTo(c.supervisor().getUsername());   // the approver acted
        assertThat((String) approved.get("after_json")).contains(c.cashier().getUsername()) // who asked
                .doesNotContain(token);    }

    @Test
    void wrongSupervisorPassword_isRejected_andCountsTowardTheirLockout() throws Exception {
        Counter c = counter();

        HttpResponse<String> response = approve(c, "VOID_BILL", "bill:2", c.supervisor().getUsername(), "Wrong-Password-1");

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(code(response)).isEqualTo("OVERRIDE_REJECTED");
        assertThat(jdbc.queryForObject("SELECT failed_login_count FROM app_user WHERE id = ?", Integer.class, c.supervisor().getId()))
                .isEqualTo(1);
        Map<String, Object> rejected = lastAudit("OVERRIDE_REJECTED", "bill:2");
        assertThat(rejected.get("actor_name")).isEqualTo(c.cashier().getUsername());       // the signed-in cashier
        assertThat((String) rejected.get("after_json")).doesNotContain(c.supervisor().getUsername());    }

    @Test
    void aCashierCannotApproveWithTheirOwnCredentials() throws Exception {
        Counter c = counter();
        jdbc.update("UPDATE app_user SET must_change_password = 0 WHERE id = ?", c.cashier().getId());

        HttpResponse<String> response = approve(c, "VOID_BILL", "bill:3", c.cashier().getUsername(), SUPERVISOR_PASSWORD);

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(code(response)).isEqualTo("OVERRIDE_REJECTED");
    }

    @Test
    void aSupervisorOfAnotherBranchIsRejected() throws Exception {
        Counter here = counter();
        Counter elsewhere = counter();

        HttpResponse<String> response = approve(here, "VOID_BILL", "bill:4", elsewhere.supervisor().getUsername(), SUPERVISOR_PASSWORD);

        assertThat(response.statusCode()).isEqualTo(422);
    }

    @Test
    void theTokenIsSingleUse_andBoundToItsAction() throws Exception {
        Counter c = counter();
        String token = JsonPath.read(approve(c, "RETURN", "bill:5", c.supervisor().getUsername(), SUPERVISOR_PASSWORD).body(),
                "$.approvalToken");

        assertThat(overrideApprovals.consume(token, OverrideAction.VOID_BILL, "bill:5", c.locationId(), c.cashier().getId())).isFalse();
        assertThat(overrideApprovals.consume(token, OverrideAction.RETURN, "bill:6", c.locationId(), c.cashier().getId())).isFalse();
        assertThat(overrideApprovals.consume(token, OverrideAction.RETURN, "bill:5", c.locationId(), c.cashier().getId())).isTrue();
        assertThat(overrideApprovals.consume(token, OverrideAction.RETURN, "bill:5", c.locationId(), c.cashier().getId())).isFalse();
        assertThat(auditCount("OVERRIDE_USED", "bill:5")).isOne();   // the three refused consumes write nothing
        assertThat((String) lastAudit("OVERRIDE_USED", "bill:5").get("after_json")).doesNotContain(token);
    }

    @Test
    void anExpiredTokenIsUseless() throws Exception {
        Counter c = counter();
        String token = JsonPath.read(approve(c, "PRICE_CHANGE", "bill:7", c.supervisor().getUsername(), SUPERVISOR_PASSWORD).body(),
                "$.approvalToken");
        jdbc.update("""
                UPDATE override_approval SET created_at = DATEADD(minute, -10, SYSUTCDATETIME()),
                       expires_at = DATEADD(minute, -5, SYSUTCDATETIME()) WHERE target_ref = 'bill:7'""");

        assertThat(overrideApprovals.consume(token, OverrideAction.PRICE_CHANGE, "bill:7", c.locationId(), c.cashier().getId())).isFalse();
    }

    // ---- helpers ---------------------------------------------------------------

    private Counter counter() throws Exception {
        int n = SEQ.incrementAndGet();
        long companyId = id(postAsAdmin("/api/v1/companies",
                "{\"code\":\"OV-%d\",\"name\":\"Override Co\",\"panVatNo\":\"%d\"}".formatted(n, 750_000_000 + n)));
        long branchId = id(postAsAdmin("/api/v1/companies/" + companyId + "/branches", "{\"code\":\"OB-%d\",\"name\":\"Branch\"}".formatted(n)));
        long locationId = id(postAsAdmin("/api/v1/companies/" + companyId + "/branches/" + branchId + "/locations",
                "{\"code\":\"OL-%d\",\"name\":\"Counter\",\"type\":\"RETAIL_STORE\",\"allowsSale\":true}".formatted(n)));

        AppUser cashier = user("cash", "CASHIER", AccessScope.location(locationId));
        AppUser supervisor = user("sup", "BRANCH_MANAGER", AccessScope.branch(branchId));
        jdbc.update("UPDATE app_user SET must_change_password = 0 WHERE id = ?", supervisor.getId());

        String cashierSession = createSession(new PharmaUserPrincipal(cashier.getId(), cashier.getUsername(), "Cashier",
                null, true, false, false, Map.of("organization.read", Set.of(AccessScope.location(locationId)))), Map.of());
        return new Counter(branchId, locationId, cashier, cashierSession, supervisor);
    }

    private AppUser user(String prefix, String roleCode, AccessScope scope) {
        AppUser user = users.saveAndFlush(new AppUser(unique(prefix), "Override Test", encoder.encode(SUPERVISOR_PASSWORD)));
        grants.saveAndFlush(new UserRoleScope(user, roles.findByCode(roleCode).orElseThrow(), scope));
        return user;
    }

    private HttpResponse<String> approve(Counter c, String action, String target, String username, String password) throws Exception {
        String json = """
                {"action":"%s","targetRef":"%s","locationId":%d,"reason":"test",
                 "supervisorUsername":"%s","supervisorPassword":"%s"}""".formatted(action, target, c.locationId(), username, password);
        return send(withSession(request("/api/v1/overrides"), c.cashierSession())
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json)));
    }

    private HttpResponse<String> postAsAdmin(String path, String json) throws Exception {
        HttpResponse<String> response = send(asAdmin(request(path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)));
        assertThat(response.statusCode()).as(path).isEqualTo(201);
        return response;
    }

    private static long id(HttpResponse<String> response) {
        return ((Number) JsonPath.read(response.body(), "$.id")).longValue();
    }

    private static String code(HttpResponse<String> response) {
        return JsonPath.read(response.body(), "$.code");
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private Map<String, Object> lastAudit(String action, String targetRef) {
        return jdbc.queryForMap("""
                SELECT TOP 1 * FROM dbo.audit_log WHERE action = ? AND after_json LIKE ? ORDER BY id DESC""",
                action, "%\"" + targetRef + "\"%");
    }

    private int auditCount(String action, String targetRef) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM dbo.audit_log WHERE action = ? AND after_json LIKE ?",
                Integer.class, action, "%\"" + targetRef + "\"%");
    }
}