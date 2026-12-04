package np.pharmaplus.platform.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;   // ← copy the exact import from UserAdminWriteIntegrationTest
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Settings API through the real security chain. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SettingsHttpIntegrationTest extends AbstractIntegrationTest {

    private static final String LOCKOUT = "/api/v1/settings/" + SettingKey.LOCKOUT_MAX_ATTEMPTS.key();

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired SettingsService settings;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void backToDefaults() {
        jdbc.update("DELETE FROM dbo.app_setting");
        settings.evictCache();
    }

    @Test
    void adminSeesEverySetting() throws Exception {
        var response = send(asAdmin(request("/api/v1/settings")).GET());

        assertThat(response.statusCode()).isEqualTo(200);
        List<String> keys = JsonPath.read(response.body(), "$[*].key");
        assertThat(keys).hasSize(SettingKey.values().length);
    }

    @Test
    void updateThenStaleUpdateIsAConflict() throws Exception {
        var first = send(asAdmin(json(request(LOCKOUT))).PUT(body("""
                {"value": "6", "version": null}""")));
        assertThat(first.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(first.body(), "$.value")).isEqualTo("6");

        var stale = send(asAdmin(json(request(LOCKOUT))).PUT(body("""
                {"value": "7", "version": null}""")));
        assertThat(stale.statusCode()).isEqualTo(409);
    }

    @Test
    void outOfRangeIsRejectedWithDetails() throws Exception {
        var response = send(asAdmin(json(request(LOCKOUT))).PUT(body("""
                {"value": "0", "version": null}""")));

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo("INVALID_SETTING_VALUE");
        assertThat((String) JsonPath.read(response.body(), "$.reason")).isEqualTo("OUT_OF_RANGE");
        assertThat((String) JsonPath.read(response.body(), "$.min")).isEqualTo("3");
    }

    @Test
    void unknownSettingIsNotFound() throws Exception {
        var response = send(asAdmin(json(request("/api/v1/settings/no.such.setting"))).PUT(body("""
                {"value": "1", "version": null}""")));

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo("UNKNOWN_SETTING");
    }

    @Test
    void resetOverHttp() throws Exception {
        var changed = send(asAdmin(json(request(LOCKOUT))).PUT(body("""
                {"value": "6", "version": null}""")));
        int version = JsonPath.read(changed.body(), "$.version");

        var reset = send(asAdmin(json(request(LOCKOUT + "/reset"))).POST(body("""
                {"version": %d}""".formatted(version))));

        assertThat(reset.statusCode()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(reset.body(), "$.changed")).isFalse();
        assertThat((String) JsonPath.read(reset.body(), "$.value")).isEqualTo("5");
    }

    @Test
    void anySignedInUserGetsOnlyClientValues() throws Exception {
        String session = createSession(user(Map.of()), Map.of());

        var response = send(withSession(request("/api/v1/settings/client"), session).GET());

        assertThat(response.statusCode()).isEqualTo(200);
        Map<String, String> values = JsonPath.read(response.body(), "$");
        assertThat(values).containsKey(SettingKey.SESSION_IDLE_TIMEOUT_MINUTES.key())
                .doesNotContainKey(SettingKey.LOCKOUT_MAX_ATTEMPTS.key());
    }

    @Test
    void withoutThePermissionEverythingElseIsForbidden() throws Exception {
        String session = createSession(user(Map.of()), Map.of());

        assertThat(send(withSession(request("/api/v1/settings"), session).GET()).statusCode()).isEqualTo(403);
        assertThat(send(withSession(json(request(LOCKOUT)), session).PUT(body("""
                {"value": "6", "version": null}"""))).statusCode()).isEqualTo(403);
    }

    @Test
    void thePermissionBelowGlobalIsNotEnough() throws Exception {
        // Settings are global: a company-level owner must not change lockout for every company.
        String session = createSession(user(Map.of(
                PlatformAccessRules.SETTINGS_MANAGE, Set.of(AccessScope.company(1L)))), Map.of());

        assertThat(send(withSession(request("/api/v1/settings"), session).GET()).statusCode()).isEqualTo(403);
    }

    @Test
    void anonymousIsUnauthorizedAndUnknownUrlsAreDenied() throws Exception {
        assertThat(send(request("/api/v1/settings/client").GET()).statusCode()).isEqualTo(401);
        assertThat(send(asAdmin(request("/api/v1/settings/a/b/c")).GET()).statusCode()).isEqualTo(403);
    }

    // ---- helpers ----

    private PharmaUserPrincipal user(Map<String, Set<AccessScope>> permissions) {
        return new PharmaUserPrincipal(0L, unique("settings.user"), "User", null, true, false, false, permissions);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private static HttpRequest.Builder json(HttpRequest.Builder request) {
        return request.header("Content-Type", "application/json");
    }

    private static HttpRequest.BodyPublisher body(String json) {
        return BodyPublishers.ofString(json);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}