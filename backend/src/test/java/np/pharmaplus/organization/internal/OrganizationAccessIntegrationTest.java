package np.pharmaplus.organization.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Permission + scope rules over real HTTP. Writes are sent with an empty body:
 * 400 (validation) proves the request got PAST security, 403 proves it was stopped.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OrganizationAccessIntegrationTest extends AbstractIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;

    @Test
    void globalStaffCanRead_butNotCreate_andDenialIsProblemJson() throws Exception {
        long a = createCompany();
        String staff = sessionWith(Map.of("organization.read", Set.of(AccessScope.global())));

        assertThat(get(staff, "/api/v1/companies/" + a).statusCode()).isEqualTo(200);
        HttpResponse<String> denied = post(staff, "/api/v1/companies");
        assertThat(denied.statusCode()).isEqualTo(403);
        assertThat((String) JsonPath.read(denied.body(), "$.code")).isEqualTo("ACCESS_DENIED");
    }

    @Test
    void companyScopedUserReadsOwnCompanyOnly() throws Exception {
        long a = createCompany();
        long b = createCompany();
        String user = sessionWith(Map.of("organization.read", Set.of(AccessScope.company(a))));

        assertThat(get(user, "/api/v1/companies/" + a).statusCode()).isEqualTo(200);
        assertThat(get(user, "/api/v1/companies/" + b).statusCode()).isEqualTo(403);
    }

    @Test
    void listingAllCompaniesNeedsGlobalRead() throws Exception {
        long a = createCompany();
        String scoped = sessionWith(Map.of("organization.read", Set.of(AccessScope.company(a))));
        String global = sessionWith(Map.of("organization.read", Set.of(AccessScope.global())));

        assertThat(get(scoped, "/api/v1/companies").statusCode()).isEqualTo(403);
        assertThat(get(global, "/api/v1/companies").statusCode()).isEqualTo(200);
    }

    @Test
    void branchManagerAtCompanyA_canCreateBranchesThereOnly() throws Exception {
        long a = createCompany();
        long b = createCompany();
        String manager = sessionWith(Map.of("organization.branch.manage", Set.of(AccessScope.company(a))));

        assertThat(post(manager, "/api/v1/companies/" + a + "/branches").statusCode()).isEqualTo(400);  // past security
        assertThat(post(manager, "/api/v1/companies/" + b + "/branches").statusCode()).isEqualTo(403);
    }

    @Test
    void companyManagerCanUpdateOwnCompanyOnly() throws Exception {
        long a = createCompany();
        long b = createCompany();
        String manager = sessionWith(Map.of("organization.company.manage", Set.of(AccessScope.company(a))));

        assertThat(put(manager, "/api/v1/companies/" + a).statusCode()).isEqualTo(400);
        assertThat(put(manager, "/api/v1/companies/" + b).statusCode()).isEqualTo(403);
    }

    @Test
    void noPermissionsMeansNoAccess() throws Exception {
        long a = createCompany();
        String nobody = sessionWith(Map.of());

        assertThat(get(nobody, "/api/v1/companies/" + a).statusCode()).isEqualTo(403);
    }

    @Test
    void unknownOrganizationUrlsAreDenied_evenForAdmin() throws Exception {
        long a = createCompany();

        HttpResponse<String> response = send(asAdmin(request("/api/v1/companies/" + a + "/something-new")).GET());

        assertThat(response.statusCode()).isEqualTo(403);
    }

    // ---- helpers ---------------------------------------------------------------

    private long createCompany() throws Exception {
        int n = SEQ.incrementAndGet();
        String body = """
                {"code":"ACC-%d","name":"Access Test Co","panVatNo":"%d"}
                """.formatted(n, 710_000_000 + n);
        HttpResponse<String> created = send(asAdmin(request("/api/v1/companies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)));
        assertThat(created.statusCode()).isEqualTo(201);
        return ((Number) JsonPath.read(created.body(), "$.id")).longValue();
    }

    private String sessionWith(Map<String, Set<AccessScope>> permissions) {
        int n = SEQ.incrementAndGet();
        return createSession(new PharmaUserPrincipal(0L, "scoped" + n, "Scoped", null,
                true, false, false, permissions), Map.of());
    }

    private HttpResponse<String> get(String session, String path) throws Exception {
        return send(withSession(request(path), session).GET());
    }

    private HttpResponse<String> post(String session, String path) throws Exception {
        return send(withSession(request(path), session).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}")));
    }

    private HttpResponse<String> put(String session, String path) throws Exception {
        return send(withSession(request(path), session).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{}")));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}