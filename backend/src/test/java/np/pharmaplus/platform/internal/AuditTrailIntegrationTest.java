package np.pharmaplus.platform.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;   // ← same import as SettingsHttpIntegrationTest
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditTrailIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Temporary-Pass-2026";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired SettingsTestSupport settingsSupport;

    @AfterEach
    void restoreSettings() {
        settingsSupport.resetAll();
    }

    @Test
    void createUserWritesUserAndGrantWithOneCorrelationId() throws Exception {
        long userId = createUser(unique("audit.user"));

        List<Map<String, Object>> rows = rowsFor("AppUser", userId);
        assertThat(rows).extracting(r -> r.get("action")).containsExactly("USER_CREATED", "ROLE_GRANTED");
        assertThat(rows).extracting(r -> r.get("actor_name")).containsOnly("test.admin");
        assertThat(rows.get(0).get("correlation_id")).isNotNull().isEqualTo(rows.get(1).get("correlation_id"));
        assertThat((String) rows.get(0).get("after_json")).doesNotContainIgnoringCase("password");
    }

    @Test
    void loginRecordsSuccessWithTheForwardedClientIp() throws Exception {
        String username = unique("audit.login");
        long userId = createUser(username);

        var response = login(username, PASSWORD, "203.0.113.7");

        assertThat(response.statusCode()).isEqualTo(200);
        Map<String, Object> row = last("AppUser", userId);
        assertThat(row).containsEntry("action", "LOGIN_SUCCEEDED").containsEntry("actor_name", username)
                .containsEntry("client_ip", "203.0.113.7");
    }

    @Test
    void failedLoginIsKeptEvenThoughTheRequestFails() throws Exception {
        String username = unique("audit.fail");
        long userId = createUser(username);

        assertThat(login(username, "Wrong-Password-1", null).statusCode()).isEqualTo(401);

        assertThat(last("AppUser", userId)).containsEntry("action", "LOGIN_FAILED").containsEntry("actor_name", "anonymous");
    }

    @Test
    void unknownUsernameIsNotStored() throws Exception {
        String typed = unique("maybe-a-password-");

        login(typed, "Wrong-Password-1", null);

        Integer leaks = jdbc.queryForObject("""
                SELECT COUNT(*) FROM dbo.audit_log
                WHERE CONCAT(actor_name, entity_id, reason, before_json, after_json) LIKE ?""", Integer.class, "%" + typed + "%");
        assertThat(leaks).isZero();
    }

    @Test
    void settingChangeRecordsBeforeAndAfter() throws Exception {
        String key = SettingKey.LOCKOUT_MAX_ATTEMPTS.key();
        send(asAdmin(json(request("/api/v1/settings/" + key))).PUT(BodyPublishers.ofString("""
                {"value": "6", "version": null}""")));

        Map<String, Object> row = last("Setting", key);
        assertThat(row).containsEntry("action", "SETTING_CHANGED");
        assertThat((String) row.get("before_json")).contains("5");
        assertThat((String) row.get("after_json")).contains("6");
    }

    @Test
    void rejectedChangeLeavesNoEntry() throws Exception {
        String key = SettingKey.LOCKOUT_MAX_ATTEMPTS.key();
        var response = send(asAdmin(json(request("/api/v1/settings/" + key))).PUT(BodyPublishers.ofString("""
                {"value": "0", "version": null}""")));

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(rowsFor("Setting", key)).noneMatch(r -> String.valueOf(r.get("after_json")).contains("\"0\""));
    }

    // ---- helpers ----

    private long createUser(String username) throws Exception {
        var response = send(asAdmin(json(request("/api/v1/users"))).POST(BodyPublishers.ofString("""
                {"username": "%s", "displayName": "Audit Test", "temporaryPassword": "%s",
                 "grants": [{"roleCode": "STAFF", "scope": {"level": "GLOBAL"}}]}""".formatted(username, PASSWORD))));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return ((Number) JsonPath.read(response.body(), "$.user.id")).longValue();
    }

    private HttpResponse<String> login(String username, String password, String forwardedFor) throws Exception {
        var csrf = send(request("/api/v1/auth/csrf").GET());
        String token = csrf.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("XSRF-TOKEN=")).findFirst().orElseThrow()
                .split(";")[0].substring("XSRF-TOKEN=".length());
        var builder = json(request("/api/v1/auth/login"))
                .header("Cookie", "XSRF-TOKEN=" + token).header("X-XSRF-TOKEN", token)
                .POST(BodyPublishers.ofString("""
                        {"username": "%s", "password": "%s"}""".formatted(username, password)));
        if (forwardedFor != null) {
            builder.header("X-Forwarded-For", forwardedFor);
        }
        return send(builder);
    }

    private List<Map<String, Object>> rowsFor(String entityType, Object entityId) {
        return jdbc.queryForList("SELECT * FROM dbo.audit_log WHERE entity_type = ? AND entity_id = ? ORDER BY id",
                entityType, String.valueOf(entityId));
    }

    private Map<String, Object> last(String entityType, Object entityId) {
        List<Map<String, Object>> rows = rowsFor(entityType, entityId);
        assertThat(rows).isNotEmpty();
        return rows.get(rows.size() - 1);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private static HttpRequest.Builder json(HttpRequest.Builder request) {
        return request.header("Content-Type", "application/json");
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}