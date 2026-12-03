package np.pharmaplus.platform.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditQueryIntegrationTest extends AbstractIntegrationTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired AuditLog audit;

    @Test
    void filtersByEntity_newestFirst_withBeforeAndAfterAsObjects() throws Exception {
        String id = seed(3);

        var response = get("/api/v1/audit?entityType=QueryTest&entityId=" + id);

        assertThat(response.statusCode()).isEqualTo(200);
        List<Integer> ids = JsonPath.read(response.body(), "$.items[*].id");
        assertThat(ids).hasSize(3).isSortedAccordingTo((a, b) -> Integer.compare(b, a));
        assertThat((String) JsonPath.read(response.body(), "$.items[0].after.step")).isEqualTo("2");
        assertThat((String) JsonPath.read(response.body(), "$.items[0].actorName")).isEqualTo("query.tester");
        assertThat((Boolean) JsonPath.read(response.body(), "$.hasMore")).isFalse();
    }

    @Test
    void filtersByAction() throws Exception {
        String id = seed(3);   // SETTING_CHANGED, SETTING_CHANGED, SETTING_RESET

        var response = get("/api/v1/audit?entityType=QueryTest&entityId=" + id + "&action=SETTING_RESET");

        assertThat((List<?>) JsonPath.read(response.body(), "$.items")).hasSize(1);
    }

    @Test
    void pagesWithHasMore() throws Exception {
        String id = seed(3);
        String base = "/api/v1/audit?entityType=QueryTest&entityId=" + id + "&size=2";

        var first = get(base + "&page=0");
        var second = get(base + "&page=1");

        assertThat((List<?>) JsonPath.read(first.body(), "$.items")).hasSize(2);
        assertThat((Boolean) JsonPath.read(first.body(), "$.hasMore")).isTrue();
        assertThat((List<?>) JsonPath.read(second.body(), "$.items")).hasSize(1);
        assertThat((Boolean) JsonPath.read(second.body(), "$.hasMore")).isFalse();
    }

    @Test
    void rowsOutsideTheRangeAreNotReturned() throws Exception {
        String id = seed(1);
        String tomorrow = enc(Instant.now().plus(1, ChronoUnit.DAYS).toString());
        String dayAfter = enc(Instant.now().plus(2, ChronoUnit.DAYS).toString());

        var response = get("/api/v1/audit?entityType=QueryTest&entityId=" + id + "&from=" + tomorrow + "&to=" + dayAfter);

        assertThat((List<?>) JsonPath.read(response.body(), "$.items")).isEmpty();
    }

    @Test
    void badParametersAre4xx_notServerErrors() throws Exception {
        assertThat(get("/api/v1/audit?size=500").statusCode()).isEqualTo(400);
        assertThat(get("/api/v1/audit?action=NOT_AN_ACTION").statusCode()).isEqualTo(400);
        assertThat(get("/api/v1/audit?from=yesterday").statusCode()).isEqualTo(400);

        String later = enc(Instant.now().toString());
        String earlier = enc(Instant.now().minus(1, ChronoUnit.DAYS).toString());
        var reversed = get("/api/v1/audit?from=" + later + "&to=" + earlier);
        assertThat(reversed.statusCode()).isBetween(400, 422);
        assertThat((String) JsonPath.read(reversed.body(), "$.code")).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void onlyGlobalAuditReadersMayRead() throws Exception {
        String nobody = createSession(user(Map.of()), Map.of());
        String companyOwner = createSession(user(Map.of(
                PlatformAccessRules.AUDIT_READ, Set.of(AccessScope.company(1L)))), Map.of());

        assertThat(send(withSession(request("/api/v1/audit"), nobody).GET()).statusCode()).isEqualTo(403);
        assertThat(send(withSession(request("/api/v1/audit"), companyOwner).GET()).statusCode()).isEqualTo(403);
        assertThat(send(request("/api/v1/audit").GET()).statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/audit/anything").statusCode()).isEqualTo(403);
    }

    // ---- helpers ----

    /** n events for one fresh entity id, oldest first; the last one is SETTING_RESET when n = 3. */
    private String seed(int n) {
        String id = unique("q-");
        for (int i = 0; i < n; i++) {
            AuditAction action = (n == 3 && i == 2) ? AuditAction.SETTING_RESET : AuditAction.SETTING_CHANGED;
            audit.record(AuditEvent.of(action).entity("QueryTest", id)
                    .after(Map.of("step", String.valueOf(i))).actor(99L, "query.tester"));
        }
        return id;
    }

    private PharmaUserPrincipal user(Map<String, Set<AccessScope>> permissions) {
        return new PharmaUserPrincipal(0L, unique("audit.reader"), "Reader", null, true, false, false, permissions);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return send(asAdmin(request(path)).GET());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}