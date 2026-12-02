package np.pharmaplus.identity.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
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
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** Change-password, the must-change gate, and ending other sessions, over real HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PasswordChangeIntegrationTest extends AbstractIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String OLD = "Correct-Horse-1";
    private static final String NEW = "New-Strong-Pass-1";
    private static final String SOME_COMPANY = "/api/v1/companies/999999999";

    /** A logged-in browser: its session cookie and CSRF token. */
    private record Browser(String session, String csrf) { }

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired AppUserRepository users;
    @Autowired RoleRepository roles;
    @Autowired UserRoleScopeRepository grants;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    @Test
    void mustChangeUserIsBlockedFromTheApi_butCanSeeMe() throws Exception {
        Browser browser = login(createUser().getUsername(), OLD);      // new users must change their password

        HttpResponse<String> blocked = get(browser, SOME_COMPANY);
        assertThat(blocked.statusCode()).isEqualTo(403);
        assertThat((String) JsonPath.read(blocked.body(), "$.code")).isEqualTo("PASSWORD_CHANGE_REQUIRED");
        assertThat(get(browser, "/api/v1/auth/me").statusCode()).isEqualTo(200);
    }

    @Test
    void changingThePasswordLiftsTheGate_andOnlyTheNewPasswordWorks() throws Exception {
        AppUser user = createUser();
        Browser browser = login(user.getUsername(), OLD);

        HttpResponse<String> changed = post(browser, "/api/v1/auth/password", changeJson(OLD, NEW));

        assertThat(changed.statusCode()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(changed.body(), "$.mustChangePassword")).isFalse();
        Browser after = new Browser(cookie(changed, "PP_SESSION").orElseThrow(), browser.csrf());
        assertThat(get(after, SOME_COMPANY).statusCode()).isEqualTo(404);                  // past the gate
        assertThat(jdbc.queryForObject("SELECT must_change_password FROM app_user WHERE id = ?", Boolean.class, user.getId())).isFalse();
        assertThat(jdbc.queryForObject("SELECT password_changed_at FROM app_user WHERE id = ?", Object.class, user.getId())).isNotNull();
        assertThat(loginResponse(user.getUsername(), OLD).statusCode()).isEqualTo(401);
        assertThat(loginResponse(user.getUsername(), NEW).statusCode()).isEqualTo(200);
    }

    @Test
    void changingThePasswordEndsOtherSessions_keepsThisOne_andRotatesItsId() throws Exception {
        AppUser user = createUser();
        Browser laptop = login(user.getUsername(), OLD);
        Browser phone = login(user.getUsername(), OLD);

        HttpResponse<String> changed = post(laptop, "/api/v1/auth/password", changeJson(OLD, NEW));

        String newLaptopSession = cookie(changed, "PP_SESSION").orElseThrow();
        assertThat(newLaptopSession).isNotEqualTo(laptop.session());
        assertThat(get(new Browser(newLaptopSession, laptop.csrf()), "/api/v1/auth/me").statusCode()).isEqualTo(200);
        assertThat(get(laptop, "/api/v1/auth/me").statusCode()).isEqualTo(401);              // old ID is gone
        assertThat(get(phone, "/api/v1/auth/me").statusCode()).isEqualTo(401);               // other device logged out
    }

    @Test
    void wrongCurrentPasswordIs422_andCountsTowardLockout() throws Exception {
        AppUser user = createUser();
        Browser browser = login(user.getUsername(), OLD);

        HttpResponse<String> response = post(browser, "/api/v1/auth/password", changeJson("Wrong-Password-1", NEW));

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo("CURRENT_PASSWORD_INCORRECT");
        assertThat(jdbc.queryForObject("SELECT failed_login_count FROM app_user WHERE id = ?", Integer.class, user.getId()))
                .isEqualTo(1);
    }

    @Test
    void weakNewPasswordIs422WithTheBrokenRules() throws Exception {
        Browser browser = login(createUser().getUsername(), OLD);

        HttpResponse<String> response = post(browser, "/api/v1/auth/password", changeJson(OLD, "short"));

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo("PASSWORD_POLICY_VIOLATION");
        assertThat((List<String>) JsonPath.read(response.body(), "$.violations")).contains("TOO_SHORT");
    }

    @Test
    void changePasswordNeedsCsrf() throws Exception {
        Browser browser = login(createUser().getUsername(), OLD);

        HttpResponse<String> response = send(request("/api/v1/auth/password")
                .header("Cookie", "PP_SESSION=" + browser.session())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(changeJson(OLD, NEW))));

        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void passwordOver72BytesAtLoginIsAGenericFailure_andCounted() throws Exception {
        AppUser user = createUser();

        HttpResponse<String> response = loginResponse(user.getUsername(), "क".repeat(30));   // 30 chars, 90 bytes

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo("INVALID_CREDENTIALS");
        assertThat(jdbc.queryForObject("SELECT failed_login_count FROM app_user WHERE id = ?", Integer.class, user.getId()))
                .isEqualTo(1);
    }

    @Test
    void changePasswordRequestNeverPrintsPasswords() {
        assertThat(new np.pharmaplus.identity.api.AuthDtos.ChangePasswordRequest(OLD, NEW).toString())
                .doesNotContain(OLD).doesNotContain(NEW);
    }

    // ---- helpers ---------------------------------------------------------------

    private AppUser createUser() {
        AppUser user = users.saveAndFlush(new AppUser("pwd" + SEQ.incrementAndGet(), "Password Test", encoder.encode(OLD)));
        grants.saveAndFlush(new UserRoleScope(user, roles.findByCode("STAFF").orElseThrow(), AccessScope.global()));
        return user;
    }

    private Browser login(String username, String password) throws Exception {
        HttpResponse<String> response = loginResponse(username, password);
        assertThat(response.statusCode()).isEqualTo(200);
        return new Browser(cookie(response, "PP_SESSION").orElseThrow(), cookie(response, "XSRF-TOKEN").orElseThrow());
    }

    private HttpResponse<String> loginResponse(String username, String password) throws Exception {
        String csrf = cookie(send(request("/api/v1/auth/csrf").GET()), "XSRF-TOKEN").orElseThrow();
        return send(request("/api/v1/auth/login")
                .header("Cookie", "XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}")));
    }

    private HttpResponse<String> get(Browser browser, String path) throws Exception {
        return send(request(path).header("Cookie", "PP_SESSION=" + browser.session()).GET());
    }

    private HttpResponse<String> post(Browser browser, String path, String json) throws Exception {
        return send(request(path)
                .header("Cookie", "PP_SESSION=" + browser.session() + "; XSRF-TOKEN=" + browser.csrf())
                .header("X-XSRF-TOKEN", browser.csrf())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)));
    }

    private static String changeJson(String current, String next) {
        return "{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}";
    }

    private static Optional<String> cookie(HttpResponse<?> response, String name) {
        return response.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith(name + "="))
                .map(c -> c.substring(name.length() + 1, c.contains(";") ? c.indexOf(';') : c.length()))
                .filter(v -> !v.isEmpty())
                .reduce((first, second) -> second);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}