package np.pharmaplus.identity.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** ADR-017 R2-R4, R6-R8 over real HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UserAdminWriteIntegrationTest extends AbstractIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String TEMP = "Temp-Password-1";

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired AppUserRepository users;
    @Autowired RoleRepository roles;
    @Autowired UserRoleScopeRepository grants;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired SessionRepository<? extends Session> sessionRepository;

    @Test
    void globalAdminCreatesAUserWhoMustChangePassword() throws Exception {
        String username = unique("new");

        HttpResponse<String> created = post(globalAdmin(), "/api/v1/users", createJson(username, TEMP, ""));

        assertThat(created.statusCode()).isEqualTo(201);
        assertThat((Boolean) JsonPath.read(created.body(), "$.user.mustChangePassword")).isTrue();
        assertThat(jdbc.queryForObject("SELECT password_hash FROM app_user WHERE username = ?", String.class, username))
                .startsWith("{bcrypt}");
    }

    @Test
    void nonGlobalAdminMustGiveAGrant() throws Exception {
        long a = createCompany();

        HttpResponse<String> response = post(companyAdmin(a), "/api/v1/users", createJson(unique("new"), TEMP, ""));

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(code(response)).isEqualTo("GRANT_REQUIRED");
    }

    @Test
    void companyAdminCanCreateACashierInsideTheCompany() throws Exception {
        long a = createCompany();

        HttpResponse<String> response = post(companyAdmin(a), "/api/v1/users",
                createJson(unique("cash"), TEMP, grantJson("CASHIER", "COMPANY", a)));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat((String) JsonPath.read(response.body(), "$.grants[0].roleCode")).isEqualTo("CASHIER");
    }

    @Test
    void cannotGrantARoleWithPermissionsYouDoNotHold() throws Exception {
        long a = createCompany();

        HttpResponse<String> response = post(companyAdmin(a), "/api/v1/users",
                createJson(unique("bm"), TEMP, grantJson("BRANCH_MANAGER", "COMPANY", a)));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(code(response)).isEqualTo("ROLE_EXCEEDS_YOUR_PERMISSIONS");
    }

    @Test
    void cannotGrantOutsideYourScope() throws Exception {
        long a = createCompany();
        long b = createCompany();

        HttpResponse<String> response = post(companyAdmin(a), "/api/v1/users",
                createJson(unique("out"), TEMP, grantJson("CASHIER", "COMPANY", b)));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(code(response)).isEqualTo("ACCESS_DENIED");
    }

    @Test
    void duplicateUsernameIs409() throws Exception {
        String username = unique("dup");
        post(globalAdmin(), "/api/v1/users", createJson(username, TEMP, ""));

        HttpResponse<String> again = post(globalAdmin(), "/api/v1/users", createJson(username.toUpperCase(), TEMP, ""));

        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(code(again)).isEqualTo("DUPLICATE_USERNAME");
    }

    @Test
    void weakTemporaryPasswordIsRejected() throws Exception {
        HttpResponse<String> response = post(globalAdmin(), "/api/v1/users", createJson(unique("weak"), "short", ""));

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(code(response)).isEqualTo("PASSWORD_POLICY_VIOLATION");
    }

    @Test
    void revokingAGrantEndsTheUsersSessions() throws Exception {
        long a = createCompany();
        AppUser user = userWith("STAFF", AccessScope.company(a));
        UserRoleScope grant = grants.findActiveGrantsWithPermissions(user.getId()).getFirst();
        String usersSession = createSession(principalFor(user), Map.of());

        HttpResponse<String> response = post(globalAdmin(),
                "/api/v1/users/" + user.getId() + "/grants/" + grant.getId() + "/revoke", "");

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat((Object) sessionRepository.findById(usersSession)).isNull();
    }

    @Test
    void nobodyCanRevokeTheirOwnGrant() throws Exception {
        long a = createCompany();
        AppUser self = userWith("STAFF", AccessScope.company(a));
        UserRoleScope grant = grants.findActiveGrantsWithPermissions(self.getId()).getFirst();
        Map<String, Set<AccessScope>> permissions = new HashMap<>(allGlobal());
        String selfSession = createSession(new PharmaUserPrincipal(self.getId(), self.getUsername(), "Self", null,
                true, false, false, permissions), Map.of());

        HttpResponse<String> response = post(selfSession,
                "/api/v1/users/" + self.getId() + "/grants/" + grant.getId() + "/revoke", "");

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(code(response)).isEqualTo("SELF_CHANGE_NOT_ALLOWED");
    }

    @Test
    void theLastGlobalAdminCannotBeRevoked() throws Exception {
        assumeTrue(grants.countOtherActiveGlobalAdmins(-1) == 0, "test DB already has a global admin");
        AppUser onlyAdmin = userWith("SYSTEM_ADMIN", AccessScope.global());
        UserRoleScope grant = grants.findActiveGrantsWithPermissions(onlyAdmin.getId()).getFirst();

        HttpResponse<String> response = post(globalAdmin(),
                "/api/v1/users/" + onlyAdmin.getId() + "/grants/" + grant.getId() + "/revoke", "");

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(code(response)).isEqualTo("LAST_ADMIN");
    }

    // ---- helpers ---------------------------------------------------------------

    private static String createJson(String username, String password, String grantsJson) {
        return """
                {"username":"%s","displayName":"Test User","temporaryPassword":"%s","grants":[%s]}
                """.formatted(username, password, grantsJson);
    }

    private static String grantJson(String role, String level, long id) {
        return "{\"roleCode\":\"%s\",\"scope\":{\"level\":\"%s\",\"id\":%d}}".formatted(role, level, id);
    }

    /** Admin principal: every seeded permission at GLOBAL. */
    private String globalAdmin() {
        return createSession(new PharmaUserPrincipal(0L, unique("admin"), "Admin", null,
                true, false, false, allGlobal()), Map.of());
    }

    /** Company admin: can manage users and read organization at company c only. */
    private String companyAdmin(long companyId) {
        return createSession(new PharmaUserPrincipal(0L, unique("cadmin"), "Company Admin", null,
                true, false, false, Map.of(
                        "identity.user.manage", Set.of(AccessScope.company(companyId)),
                        "identity.user.read", Set.of(AccessScope.company(companyId)),
                        "organization.read", Set.of(AccessScope.company(companyId)),
                        "catalog.read", Set.of(AccessScope.company(companyId)),
                        "inventory.read", Set.of(AccessScope.company(companyId)),
                        "inventory.adjust", Set.of(AccessScope.company(companyId)),
                        "sales.read", Set.of(AccessScope.company(companyId)),
                        "sales.sell", Set.of(AccessScope.company(companyId)),
                        "sales.return", Set.of(AccessScope.company(companyId)))),
                Map.of());
    }

    private Map<String, Set<AccessScope>> allGlobal() {
        Map<String, Set<AccessScope>> all = new HashMap<>();
        jdbc.queryForList("SELECT code FROM permission", String.class).forEach(p -> all.put(p, Set.of(AccessScope.global())));
        return all;
    }

    private PharmaUserPrincipal principalFor(AppUser user) {
        return new PharmaUserPrincipal(user.getId(), user.getUsername(), "User", null, true, false, false, Map.of());
    }

    private AppUser userWith(String roleCode, AccessScope scope) {
        AppUser user = users.saveAndFlush(new AppUser(unique("uw"), "Write Test", encoder.encode(TEMP)));
        grants.saveAndFlush(new UserRoleScope(user, roles.findByCode(roleCode).orElseThrow(), scope));
        return user;
    }

    private long createCompany() throws Exception {
        int n = SEQ.incrementAndGet();
        HttpResponse<String> created = send(asAdmin(request("/api/v1/companies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"code\":\"UW-%d\",\"name\":\"Write Co\",\"panVatNo\":\"%d\"}".formatted(n, 730_000_000 + n))));
        assertThat(created.statusCode()).isEqualTo(201);
        return ((Number) JsonPath.read(created.body(), "$.id")).longValue();
    }

    private static String code(HttpResponse<String> response) {
        return JsonPath.read(response.body(), "$.code");
    }

    private HttpResponse<String> post(String session, String path, String json) throws Exception {
        return send(withSession(request(path), session).header("Content-Type", "application/json")
                .POST(json.isEmpty() ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json)));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}