package np.pharmaplus.identity.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.AuthDtos.LoginRequest;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.support.AbstractIntegrationTest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

/** Real login over HTTP against real SQL Server sessions. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthIntegrationTest extends AbstractIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String PASSWORD = "Correct-Horse-1";

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired AppUserRepository users;
    @Autowired RoleRepository roles;
    @Autowired UserRoleScopeRepository grants;
    @Autowired PasswordEncoder encoder;
    @Autowired SessionRepository<? extends Session> sessions;
    @Autowired JdbcTemplate jdbc;
    @Autowired np.pharmaplus.platform.internal.SettingsTestSupport settingsSupport;

    @AfterEach
    void restoreDefaultSettings() {
        settingsSupport.resetAll();
    }

    @Test
    void csrfEndpointSetsReadableXsrfCookie() throws Exception {
        HttpResponse<String> response = send(request("/api/v1/auth/csrf").GET());

        assertThat(response.statusCode()).isEqualTo(204);
        String setCookie = response.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("XSRF-TOKEN=")).findFirst().orElseThrow();
        assertThat(setCookie).doesNotContain("HttpOnly");   // the SPA's JS must read it
    }

    @Test
    void loginReturnsUser_setsSessionCookie_andMeWorks() throws Exception {
        AppUser user = createStaffUser();

        HttpResponse<String> login = login(user.getUsername(), PASSWORD, null);

        assertThat(login.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(login.body(), "$.username")).isEqualTo(user.getUsername());
        assertThat((String) JsonPath.read(login.body(), "$.permissions['organization.read'][0].level")).isEqualTo("GLOBAL");
        assertThat(login.headers().allValues("Set-Cookie"))
                .anySatisfy(c -> assertThat(c).startsWith("PP_SESSION=").contains("HttpOnly"));

        HttpResponse<String> me = send(request("/api/v1/auth/me")
                .header("Cookie", "PP_SESSION=" + cookie(login, "PP_SESSION").orElseThrow()).GET());
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(me.body(), "$.username")).isEqualTo(user.getUsername());
    }

    @Test
    void loginWithoutCsrfTokenIs403() throws Exception {
        HttpResponse<String> response = send(request("/api/v1/auth/login")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json("anyone", PASSWORD))));

        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void everyLoginFailureLooksTheSame() throws Exception {
        AppUser inactive = createStaffUser();
        inactive.deactivate();
        users.saveAndFlush(inactive);
        AppUser locked = createStaffUser();
        locked.recordFailedLogin(Instant.now(), 1, Duration.ofMinutes(15));
        users.saveAndFlush(locked);

        List<HttpResponse<String>> failures = List.of(
                login(createStaffUser().getUsername(), "Wrong-Password-1", null),   // wrong password
                login("no.such.user", PASSWORD, null),                             // unknown user
                login(inactive.getUsername(), PASSWORD, null),                     // inactive
                login(locked.getUsername(), PASSWORD, null));                      // locked

        for (HttpResponse<String> failure : failures) {
            assertThat(failure.statusCode()).isEqualTo(401);
            assertThat((String) JsonPath.read(failure.body(), "$.code")).isEqualTo("INVALID_CREDENTIALS");
            assertThat((String) JsonPath.read(failure.body(), "$.detail")).isEqualTo(AuthController.INVALID_CREDENTIALS_MESSAGE);
            assertThat(cookie(failure, "PP_SESSION")).isEmpty();
        }
    }

    @Test
    void loginRotatesAnExistingSessionId() throws Exception {
        String before = adminSession();

        HttpResponse<String> login = login(createStaffUser().getUsername(), PASSWORD, sessionCookie(before));

        String after = decode(cookie(login, "PP_SESSION").orElseThrow());
        assertThat(after).isNotEqualTo(before);
        assertThat((Object) sessions.findById(before)).isNull();   // old ID is gone, can't be replayed
    }

    @Test
    void loginStampsLoginTime() throws Exception {
        HttpResponse<String> login = login(createStaffUser().getUsername(), PASSWORD, null);

        Session session = sessions.findById(decode(cookie(login, "PP_SESSION").orElseThrow()));
        assertThat((Object) session.getAttribute(AbsoluteSessionTimeoutFilter.AUTHENTICATED_AT)).isInstanceOf(Instant.class);
    }

    @Test
    void loginRotatesCsrfToken() throws Exception {
        String before = fetchCsrf();

        HttpResponse<String> login = send(request("/api/v1/auth/login")
                .header("Cookie", "XSRF-TOKEN=" + before).header("X-XSRF-TOKEN", before)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(createStaffUser().getUsername(), PASSWORD))));

        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(cookie(login, "XSRF-TOKEN")).hasValueSatisfying(after -> assertThat(after).isNotEqualTo(before));
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        HttpResponse<String> login = login(createStaffUser().getUsername(), PASSWORD, null);
        String session = cookie(login, "PP_SESSION").orElseThrow();
        String csrf = cookie(login, "XSRF-TOKEN").orElseThrow();

        HttpResponse<String> logout = send(request("/api/v1/auth/logout")
                .header("Cookie", "PP_SESSION=" + session + "; XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.noBody()));

        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat((Object) sessions.findById(decode(session))).isNull();
        assertThat(send(request("/api/v1/auth/me").header("Cookie", "PP_SESSION=" + session).GET()).statusCode())
                .isEqualTo(401);
    }

    @Test
    void meWithoutSessionIs401() throws Exception {
        assertThat(send(request("/api/v1/auth/me").GET()).statusCode()).isEqualTo(401);
    }

    @Test
    void invalidLoginBodyIs400_andNeverEchoesThePassword() throws Exception {
        String tooLong = "Secret-" + "x".repeat(200);

        HttpResponse<String> response = login("", tooLong, null);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).doesNotContain("Secret-");
    }

    @Test
    void loginRequestNeverPrintsThePassword() {
        assertThat(new LoginRequest("ram", "Secret-1").toString()).doesNotContain("Secret-1");
    }

    @Test
    void unreadableStoredHashIsStillAGeneric401() throws Exception {
        AppUser user = createStaffUser();
        jdbc.update("UPDATE app_user SET password_hash = '{unknown}abc' WHERE id = ?", user.getId());

        HttpResponse<String> response = login(user.getUsername(), PASSWORD, null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo("INVALID_CREDENTIALS");
    }

    @Test
    void databaseRejectsHashWithoutAlgorithmPrefix() {
        AppUser user = createStaffUser();

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE app_user SET password_hash = '$2y$12$abcdefghijklmnopqrstuv' WHERE id = ?", user.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

        // ---- lockout (File 7) ------------------------------------------------------

        @Test
        void fiveWrongPasswordsLockTheAccount_evenForTheRightPassword() throws Exception {
            AppUser user = createStaffUser();
            for (int i = 0; i < 5; i++) {
                assertThat(login(user.getUsername(), "Wrong-Password-1", null).statusCode()).isEqualTo(401);
            }
    
            assertThat(login(user.getUsername(), PASSWORD, null).statusCode()).isEqualTo(401);
            assertThat(row(user).get("locked_until")).isNotNull();
        }
    
        @Test
        void successResetsEarlierFailures() throws Exception {
            AppUser user = createStaffUser();
            for (int i = 0; i < 4; i++) {
                login(user.getUsername(), "Wrong-Password-1", null);
            }
    
            assertThat(login(user.getUsername(), PASSWORD, null).statusCode()).isEqualTo(200);
            assertThat(row(user).get("failed_login_count")).isEqualTo(0);
            assertThat(row(user).get("last_login_at")).isNotNull();
        }
    
        @Test
        void expiredLockAllowsLoginAgain() throws Exception {
            AppUser user = createStaffUser();
            jdbc.update("UPDATE app_user SET locked_until = DATEADD(minute, -1, SYSUTCDATETIME()) WHERE id = ?", user.getId());
    
            assertThat(login(user.getUsername(), PASSWORD, null).statusCode()).isEqualTo(200);
            assertThat(row(user).get("locked_until")).isNull();
        }
    
        @Test
        void failuresWhileLockedDoNotExtendTheLock() throws Exception {
            AppUser user = createStaffUser();
            for (int i = 0; i < 5; i++) {
                login(user.getUsername(), "Wrong-Password-1", null);
            }
            Object lockedUntil = row(user).get("locked_until");
    
            login(user.getUsername(), "Wrong-Password-1", null);
    
            assertThat(row(user).get("locked_until")).isEqualTo(lockedUntil);
        }
    
        @Test
        void afterTheLockExpiresTheUserGetsFreshAttempts() throws Exception {
            AppUser user = createStaffUser();
            for (int i = 0; i < 5; i++) {
                login(user.getUsername(), "Wrong-Password-1", null);
            }
            jdbc.update("UPDATE app_user SET locked_until = DATEADD(minute, -1, SYSUTCDATETIME()) WHERE id = ?", user.getId());
    
            login(user.getUsername(), "Wrong-Password-1", null);              // 1 of 5, not an instant re-lock
    
            assertThat(row(user).get("failed_login_count")).isEqualTo(1);
            assertThat(login(user.getUsername(), PASSWORD, null).statusCode()).isEqualTo(200);
        }
    
        @Test
        void parallelWrongPasswordsAreAllCounted() {
            AppUser user = createStaffUser();
    
            CompletableFuture<?>[] attempts = IntStream.range(0, 5)
                    .mapToObj(i -> CompletableFuture.runAsync(() -> {
                        try {
                            login(user.getUsername(), "Wrong-Password-1", null);
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                    }))
                    .toArray(CompletableFuture[]::new);
            CompletableFuture.allOf(attempts).join();
    
            assertThat(row(user).get("locked_until")).isNotNull();             // no lost updates
        }

        // ---- policy from admin settings (Step 7, File 3) ------------------------------

        @Test
        void lockoutFollowsTheMaxAttemptsSetting() throws Exception {
            settingsSupport.set(SettingKey.LOCKOUT_MAX_ATTEMPTS, "3");
            AppUser user = createStaffUser();

            for (int i = 0; i < 2; i++) {
                assertThat(login(user.getUsername(), "Wrong-Password-1", null).statusCode()).isEqualTo(401);
            }
            assertThat(row(user).get("locked_until")).isNull();                // 2 < 3: not yet

            assertThat(login(user.getUsername(), "Wrong-Password-1", null).statusCode()).isEqualTo(401);
            assertThat(row(user).get("locked_until")).isNotNull();             // 3rd failure locks
            assertThat(login(user.getUsername(), PASSWORD, null).statusCode()).isEqualTo(401);
        }

        @Test
        void idleTimeoutIsFixedPerSessionAtSignIn() throws Exception {
            HttpResponse<String> withDefault = login(createStaffUser().getUsername(), PASSWORD, null);
            assertThat(sessionOf(withDefault).getMaxInactiveInterval()).isEqualTo(Duration.ofMinutes(10));
            assertThat((Integer) JsonPath.read(withDefault.body(), "$.idleTimeoutSeconds")).isEqualTo(600);

            settingsSupport.set(SettingKey.SESSION_IDLE_TIMEOUT_MINUTES, "30");
            HttpResponse<String> first = login(createStaffUser().getUsername(), PASSWORD, null);
            assertThat(sessionOf(first).getMaxInactiveInterval()).isEqualTo(Duration.ofMinutes(30));
            assertThat((Integer) JsonPath.read(first.body(), "$.idleTimeoutSeconds")).isEqualTo(1800);

            settingsSupport.set(SettingKey.SESSION_IDLE_TIMEOUT_MINUTES, "60");
            HttpResponse<String> second = login(createStaffUser().getUsername(), PASSWORD, null);
            assertThat(sessionOf(second).getMaxInactiveInterval()).isEqualTo(Duration.ofMinutes(60));
            assertThat((Integer) JsonPath.read(second.body(), "$.idleTimeoutSeconds")).isEqualTo(3600);
            assertThat(sessionOf(first).getMaxInactiveInterval())
                    .as("an admin's change never shortens a session already running")
                    .isEqualTo(Duration.ofMinutes(30));
        }

        private Session sessionOf(HttpResponse<String> login) {
            return sessions.findById(decode(cookie(login, "PP_SESSION").orElseThrow()));
        }
    
        private Map<String, Object> row(AppUser user) {
            return jdbc.queryForMap(
                    "SELECT failed_login_count, locked_until, last_login_at FROM app_user WHERE id = ?", user.getId());
        }

    // ---- helpers ---------------------------------------------------------------

    private AppUser createStaffUser() {
        AppUser user = users.saveAndFlush(new AppUser("auth" + SEQ.incrementAndGet(), "Auth Test", encoder.encode(PASSWORD)));
        grants.saveAndFlush(new UserRoleScope(user, roles.findByCode("STAFF").orElseThrow(), AccessScope.global()));
        return user;
    }

    /** The real SPA flow: GET /csrf, then POST /login with the cookie value as the header. */
    private HttpResponse<String> login(String username, String password, String extraCookie) throws Exception {
        String csrf = fetchCsrf();
        String cookies = "XSRF-TOKEN=" + csrf + (extraCookie == null ? "" : "; " + extraCookie);
        return send(request("/api/v1/auth/login")
                .header("Cookie", cookies).header("X-XSRF-TOKEN", csrf)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(username, password))));
    }

    private String fetchCsrf() throws Exception {
        return cookie(send(request("/api/v1/auth/csrf").GET()), "XSRF-TOKEN").orElseThrow();
    }

    /** Last non-empty value set for this cookie name (an emptied cookie may come first). */
    private static Optional<String> cookie(HttpResponse<?> response, String name) {
        return response.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith(name + "="))
                .map(c -> c.substring(name.length() + 1, c.contains(";") ? c.indexOf(';') : c.length()))
                .filter(v -> !v.isEmpty())
                .reduce((first, second) -> second);
    }

    private static String decode(String cookieValue) {
        return new String(Base64.getDecoder().decode(cookieValue), StandardCharsets.UTF_8);
    }

    private static String json(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}