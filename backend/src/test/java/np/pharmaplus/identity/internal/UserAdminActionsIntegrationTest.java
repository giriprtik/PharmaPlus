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

/** ADR-017 R5-R8: admin actions on other users. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UserAdminActionsIntegrationTest extends AbstractIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String PASSWORD = "Correct-Horse-1";

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired AppUserRepository users;
    @Autowired RoleRepository roles;
    @Autowired UserRoleScopeRepository grants;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired SessionRepository<? extends Session> sessionRepository;

    @Test
    void resetGivesATemporaryPassword_forcesChange_unlocks_andEndsSessions() throws Exception {
        AppUser user = userWith("STAFF", AccessScope.company(createCompany()));
        jdbc.update("UPDATE app_user SET locked_until = DATEADD(minute, 10, SYSUTCDATETIME()), must_change_password = 0 WHERE id = ?", user.getId());
        String usersSession = createSession(principalFor(user), Map.of());

        HttpResponse<String> response = post(globalAdmin(), path(user, "reset-password"), "{\"temporaryPassword\":\"Temp-Reset-Pass-1\"}");

        assertThat(response.statusCode()).isEqualTo(204);
        Map<String, Object> row = row(user);
        assertThat(row.get("must_change_password")).isEqualTo(true);
        assertThat(row.get("locked_until")).isNull();
        assertThat(encoder.matches("Temp-Reset-Pass-1", (String) row.get("password_hash"))).isTrue();
        assertThat((Object) sessionRepository.findById(usersSession)).isNull();
    }

    @Test
    void unlockClearsTheLock() throws Exception {
        AppUser user = userWith("STAFF", AccessScope.company(createCompany()));
        jdbc.update("UPDATE app_user SET locked_until = DATEADD(minute, 10, SYSUTCDATETIME()), failed_login_count = 3 WHERE id = ?", user.getId());

        assertThat(post(globalAdmin(), path(user, "unlock"), "").statusCode()).isEqualTo(204);

        assertThat(row(user).get("locked_until")).isNull();
        assertThat(row(user).get("failed_login_count")).isEqualTo(0);
    }

    @Test
    void deactivateEndsSessions_andActivateRestores() throws Exception {
        AppUser user = userWith("STAFF", AccessScope.company(createCompany()));
        String usersSession = createSession(principalFor(user), Map.of());

        assertThat(post(globalAdmin(), path(user, "deactivate"), "").statusCode()).isEqualTo(204);
        assertThat(row(user).get("is_active")).isEqualTo(false);
        assertThat((Object) sessionRepository.findById(usersSession)).isNull();

        assertThat(post(globalAdmin(), path(user, "activate"), "").statusCode()).isEqualTo(204);
        assertThat(row(user).get("is_active")).isEqualTo(true);
    }

    @Test
    void cannotActOnAUserWhoAlsoWorksOutsideYourScope() throws Exception {
        long a = createCompany();
        long b = createCompany();
        AppUser user = userWith("STAFF", AccessScope.company(a));
        grants.saveAndFlush(new UserRoleScope(user, roles.findByCode("STAFF").orElseThrow(), AccessScope.company(b)));

        HttpResponse<String> response = post(companyAdmin(a), path(user, "deactivate"), "");

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(code(response)).isEqualTo("ACCESS_DENIED");
    }

    @Test
    void cannotDeactivateYourself() throws Exception {
        AppUser self = userWith("STAFF", AccessScope.company(createCompany()));
        String selfSession = createSession(new PharmaUserPrincipal(self.getId(), self.getUsername(), "Self", null,
                true, false, false, allGlobal()), Map.of());

        HttpResponse<String> response = post(selfSession, path(self, "deactivate"), "");

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(code(response)).isEqualTo("SELF_CHANGE_NOT_ALLOWED");
    }

    @Test
    void theLastGlobalAdminCannotBeDeactivated() throws Exception {
        assumeTrue(grants.countOtherActiveGlobalAdmins(-1) == 0, "test DB already has a global admin");
        AppUser onlyAdmin = userWith("SYSTEM_ADMIN", AccessScope.global());

        HttpResponse<String> response = post(globalAdmin(), path(onlyAdmin, "deactivate"), "");

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(code(response)).isEqualTo("LAST_ADMIN");
    }

    @Test
    void profileUpdateNeedsTheCurrentVersion() throws Exception {
        AppUser user = userWith("STAFF", AccessScope.company(createCompany()));
        int version = ((Number) row(user).get("version")).intValue();
        String admin = globalAdmin();

        HttpResponse<String> stale = put(admin, "/api/v1/users/" + user.getId(),
                "{\"displayName\":\"Renamed\",\"email\":\"a@b.np\",\"version\":%d}".formatted(version - 1));
        HttpResponse<String> fresh = put(admin, "/api/v1/users/" + user.getId(),
                "{\"displayName\":\"Renamed\",\"email\":\"a@b.np\",\"version\":%d}".formatted(version));

        assertThat(stale.statusCode()).isEqualTo(409);
        assertThat(fresh.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(fresh.body(), "$.user.displayName")).isEqualTo("Renamed");
    }

    @Test
    void weakTemporaryPasswordOnResetIsRejected() throws Exception {
        AppUser user = userWith("STAFF", AccessScope.company(createCompany()));

        HttpResponse<String> response = post(globalAdmin(), path(user, "reset-password"), "{\"temporaryPassword\":\"short\"}");

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(code(response)).isEqualTo("PASSWORD_POLICY_VIOLATION");
    }

    // ---- helpers ---------------------------------------------------------------

    private static String path(AppUser user, String action) {
        return "/api/v1/users/" + user.getId() + "/" + action;
    }

    private Map<String, Object> row(AppUser user) {
        return jdbc.queryForMap(
                "SELECT must_change_password, locked_until, failed_login_count, is_active, password_hash, version FROM app_user WHERE id = ?",
                user.getId());
    }

    private String globalAdmin() {
        return createSession(new PharmaUserPrincipal(0L, "admin" + SEQ.incrementAndGet(), "Admin", null,
                true, false, false, allGlobal()), Map.of());
    }

    private String companyAdmin(long companyId) {
        return createSession(new PharmaUserPrincipal(0L, "cadmin" + SEQ.incrementAndGet(), "Company Admin", null,
                true, false, false, Map.of(
                        "identity.user.manage", Set.of(AccessScope.company(companyId)),
                        "identity.user.read", Set.of(AccessScope.company(companyId)))), Map.of());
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
        AppUser user = users.saveAndFlush(new AppUser("act" + SEQ.incrementAndGet(), "Action Test", encoder.encode(PASSWORD)));
        grants.saveAndFlush(new UserRoleScope(user, roles.findByCode(roleCode).orElseThrow(), scope));
        return user;
    }

    private long createCompany() throws Exception {
        int n = SEQ.incrementAndGet();
        HttpResponse<String> created = send(asAdmin(request("/api/v1/companies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"code\":\"UX-%d\",\"name\":\"Actions Co\",\"panVatNo\":\"%d\"}".formatted(n, 740_000_000 + n))));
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

    private HttpResponse<String> put(String session, String path, String json) throws Exception {
        return send(withSession(request(path), session).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json)));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}