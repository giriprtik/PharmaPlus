package np.pharmaplus.identity.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** ADR-017 R1: who can see whom. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UserAdminReadIntegrationTest extends AbstractIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String HASH_SOURCE = "Correct-Horse-1";

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired AppUserRepository users;
    @Autowired RoleRepository roles;
    @Autowired UserRoleScopeRepository grants;
    @Autowired PasswordEncoder encoder;

    @Test
    void globalReaderSeesEveryone() throws Exception {
        long a = createCompany();
        long b = createCompany();
        AppUser inA = userWith(AccessScope.company(a));
        AppUser inB = userWith(AccessScope.company(b));

        List<String> seen = usernames(get(reader(AccessScope.global()), "/api/v1/users"));

        assertThat(seen).contains(inA.getUsername(), inB.getUsername());
    }

    @Test
    void companyReaderSeesOnlyUsersInsideItsCompany() throws Exception {
        long a = createCompany();
        long b = createCompany();
        long branchInA = createBranch(a);
        AppUser atCompanyA = userWith(AccessScope.company(a));
        AppUser atBranchInA = userWith(AccessScope.branch(branchInA));
        AppUser atCompanyB = userWith(AccessScope.company(b));
        AppUser global = userWith(AccessScope.global());

        List<String> seen = usernames(get(reader(AccessScope.company(a)), "/api/v1/users"));

        assertThat(seen).contains(atCompanyA.getUsername(), atBranchInA.getUsername())
                .doesNotContain(atCompanyB.getUsername(), global.getUsername());
    }

    @Test
    void invisibleUserIs404_notForbidden() throws Exception {
        long a = createCompany();
        long b = createCompany();
        AppUser atCompanyB = userWith(AccessScope.company(b));

        HttpResponse<String> response = get(reader(AccessScope.company(a)), "/api/v1/users/" + atCompanyB.getId());

        assertThat(response.statusCode()).isEqualTo(404);
    }

    @Test
    void detailShowsOnlyActiveGrants() throws Exception {
        long a = createCompany();
        AppUser user = userWith(AccessScope.company(a));
        UserRoleScope revoked = grants.saveAndFlush(new UserRoleScope(user, roles.findByCode("CASHIER").orElseThrow(), AccessScope.company(a)));
        revoked.revoke("tester", Instant.now());
        grants.saveAndFlush(revoked);

        HttpResponse<String> response = get(reader(AccessScope.global()), "/api/v1/users/" + user.getId());

        assertThat(response.statusCode()).isEqualTo(200);
        List<String> roleCodes = JsonPath.read(response.body(), "$.grants[*].roleCode");
        assertThat(roleCodes).containsExactly("STAFF");
        assertThat((String) JsonPath.read(response.body(), "$.grants[0].scopeName")).isEqualTo("User Admin Co");
    }

    @Test
    void withoutReadPermissionIs403() throws Exception {
        String session = createSession(principal(Map.of("organization.read", Set.of(AccessScope.global()))), Map.of());

        assertThat(get(session, "/api/v1/users").statusCode()).isEqualTo(403);
    }

    // ---- helpers ---------------------------------------------------------------

    private AppUser userWith(AccessScope scope) {
        AppUser user = users.saveAndFlush(new AppUser("ua" + SEQ.incrementAndGet(), "User Admin Test", encoder.encode(HASH_SOURCE)));
        grants.saveAndFlush(new UserRoleScope(user, roles.findByCode("STAFF").orElseThrow(), scope));
        return user;
    }

    private String reader(AccessScope scope) {
        return createSession(principal(Map.of("identity.user.read", Set.of(scope))), Map.of());
    }

    private PharmaUserPrincipal principal(Map<String, Set<AccessScope>> permissions) {
        return new PharmaUserPrincipal(0L, "reader" + SEQ.incrementAndGet(), "Reader", null, true, false, false, permissions);
    }

    private long createCompany() throws Exception {
        int n = SEQ.incrementAndGet();
        HttpResponse<String> created = send(asAdmin(request("/api/v1/companies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"code\":\"UA-%d\",\"name\":\"User Admin Co\",\"panVatNo\":\"%d\"}".formatted(n, 720_000_000 + n))));
        assertThat(created.statusCode()).isEqualTo(201);
        return ((Number) JsonPath.read(created.body(), "$.id")).longValue();
    }

    private long createBranch(long companyId) throws Exception {
        HttpResponse<String> created = send(asAdmin(request("/api/v1/companies/" + companyId + "/branches"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"code\":\"BR-%d\",\"name\":\"Branch\"}".formatted(SEQ.incrementAndGet()))));
        assertThat(created.statusCode()).isEqualTo(201);
        return ((Number) JsonPath.read(created.body(), "$.id")).longValue();
    }

    private static List<String> usernames(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(200);
        return JsonPath.read(response.body(), "$[*].username");
    }

    private HttpResponse<String> get(String session, String path) throws Exception {
        return send(withSession(request(path), session).GET());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}