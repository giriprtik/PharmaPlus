package np.pharmaplus.catalog.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;   // ← copy the exact import from SettingsHttpIntegrationTest
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Units, categories, manufacturers, generics through the real security chain. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CatalogMastersIntegrationTest extends AbstractIntegrationTest {

    private static final String API = "/api/v1/catalog";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;

    @Test
    void manufacturerLifecycleIsNormalisedVersionedAndAudited() throws Exception {
        String code = code("MF");
        var created = post("/manufacturers", """
                {"code": " %s ", "name": "Acme %s", "country": "Nepal"}""".formatted(code.toLowerCase(Locale.ROOT), code));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        long id = id(created);
        assertThat((String) JsonPath.read(created.body(), "$.code")).isEqualTo(code);

        var updated = put("/manufacturers/" + id, """
                {"name": "Acme %s Ltd", "country": null, "version": %d}""".formatted(code, version(created)));
        assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(updated.body(), "$.name")).isEqualTo("Acme " + code + " Ltd");

        var stale = put("/manufacturers/" + id, """
                {"name": "Lost update", "version": %d}""".formatted(version(created)));
        assertThat(stale.statusCode()).isEqualTo(409);

        var deactivated = post("/manufacturers/" + id + "/deactivate", "");
        assertThat((Boolean) JsonPath.read(deactivated.body(), "$.active")).isFalse();
        post("/manufacturers/" + id + "/deactivate", "");                       // no-op: no second entry

        assertThat(actions("Manufacturer", id))
                .containsExactly("CATALOG_ENTRY_CREATED", "CATALOG_ENTRY_UPDATED", "CATALOG_ENTRY_DEACTIVATED");
    }

    @Test
    void duplicatesBadCodesAndMissingFieldsAreRejected() throws Exception {
        String code = code("MF");
        assertThat(post("/manufacturers", manufacturer(code, "Beta " + code)).statusCode()).isEqualTo(201);

        assertError(post("/manufacturers", manufacturer(code, "Other " + code)), 409, "DUPLICATE_CODE");
        assertError(post("/manufacturers", manufacturer(code("MF"), "BETA " + code)), 409, "DUPLICATE_NAME");  // CI collation
        assertError(post("/manufacturers", manufacturer("A", "Short " + code)), 422, "INVALID_CODE");
        assertError(post("/manufacturers", manufacturer("AB CD", "Space " + code)), 422, "INVALID_CODE");
        assertThat(post("/manufacturers", """
                {"code": "%s"}""".formatted(code("MF"))).statusCode()).isEqualTo(400);
        assertError(get("/manufacturers/999999999"), 404, "CATALOG_ENTRY_NOT_FOUND");
    }

    @Test
    void searchMatchesNameOrCode_filtersByActive_andTreatsWildcardsLiterally() throws Exception {
        String code = code("MF");
        long id = id(post("/manufacturers", manufacturer(code, "Zeta 100% [Pure] " + code)));

        var exact = get("/manufacturers?q=" + enc("100% [Pure] " + code));
        assertThat((Integer) JsonPath.read(exact.body(), "$.total")).isEqualTo(1);

        List<String> withPercent = JsonPath.read(get("/manufacturers?size=100&q=" + enc("%")).body(), "$.items[*].name");
        assertThat(withPercent).isNotEmpty().allSatisfy(name -> assertThat(name).contains("%"));

        post("/manufacturers/" + id + "/deactivate", "");
        assertThat((Integer) JsonPath.read(get("/manufacturers?active=true&q=" + code).body(), "$.total")).isZero();
        assertThat((Integer) JsonPath.read(get("/manufacturers?active=false&q=" + code).body(), "$.total")).isEqualTo(1);

        assertThat((Integer) JsonPath.read(get("/manufacturers?size=5000").body(), "$.size")).isEqualTo(100);
    }

    @Test
    void categoryTreeIsLimitedToThreeLevelsWithoutCycles() throws Exception {
        var a = category(null);
        var b = category(id(a));
        var c = category(id(b));

        assertTree(post("/categories", """
                {"parentId": %d, "code": "%s", "name": "Too deep"}""".formatted(id(c), code("CT"))), "TOO_DEEP");
        assertTree(put("/categories/" + id(a), """
                {"parentId": %d, "name": "Loop", "version": %d}""".formatted(id(c), version(a))), "CYCLE");
        assertTree(post("/categories/" + id(a) + "/deactivate", ""), "HAS_ACTIVE_CHILDREN");

        assertThat(post("/categories/" + id(c) + "/deactivate", "").statusCode()).isEqualTo(200);
        assertThat(post("/categories/" + id(b) + "/deactivate", "").statusCode()).isEqualTo(200);
        assertTree(post("/categories/" + id(c) + "/activate", ""), "PARENT_INACTIVE");

        assertError(post("/categories", """
                {"parentId": %d, "code": "%s", "name": "Under inactive"}""".formatted(id(b), code("CT"))),
                422, "REFERENCE_NOT_FOUND");
    }

    @Test
    void unitsAreSeededAndNewOnesCanBeAdded() throws Exception {
        List<String> codes = JsonPath.read(get("/units").body(), "$[*].code");
        assertThat(codes).contains("TABLET", "ML", "L", "PIECE");

        String code = code("U").replace('-', '_');
        var created = post("/units", """
                {"code": "%s", "name": "Unit %s"}""".formatted(code, code));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);

        assertError(post("/units", """
                {"code": "U-%s", "name": "Hyphen"}""".formatted(code)), 422, "INVALID_CODE");   // ck_unit_of_measure_code
        assertError(post("/units", """
                {"code": "%s", "name": "Tablet"}""".formatted(code("U").replace('-', '_'))), 409, "DUPLICATE_NAME");
    }

    @Test
    void genericsFollowTheSameRules() throws Exception {
        String code = code("GN");
        var created = post("/generics", """
                {"code": "%s", "name": "Paracetamol %s"}""".formatted(code, code));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertError(post("/generics", """
                {"code": "%s", "name": "PARACETAMOL %s"}""".formatted(code("GN"), code)), 409, "DUPLICATE_NAME");
        assertThat((Integer) JsonPath.read(get("/generics?q=" + code).body(), "$.total")).isEqualTo(1);
        assertThat(actions("Generic", id(created))).containsExactly("CATALOG_ENTRY_CREATED");
    }

    @Test
    void readNeedsCatalogReadInAnyScope_changesNeedManage() throws Exception {
        String cashier = createSession(user(Map.of(CatalogAccessRules.READ, Set.of(AccessScope.company(1L)))), Map.of());
        assertThat(send(withSession(request(API + "/units"), cashier).GET()).statusCode()).isEqualTo(200);
        assertThat(send(withSession(json(request(API + "/units")), cashier)
                .POST(BodyPublishers.ofString("{\"code\": \"XX\", \"name\": \"X\"}"))).statusCode()).isEqualTo(403);

        String nobody = createSession(user(Map.of()), Map.of());
        assertThat(send(withSession(request(API + "/generics"), nobody).GET()).statusCode()).isEqualTo(403);

        assertThat(send(request(API + "/units").GET()).statusCode()).isEqualTo(401);
        assertThat(send(asAdmin(request(API + "/no-such-thing")).GET()).statusCode()).isEqualTo(403);
    }

    // ---- helpers ----

    private HttpResponse<String> category(Long parentId) throws Exception {
        var response = post("/categories", """
                {"parentId": %s, "code": "%s", "name": "Cat %s"}""".formatted(parentId, code("CT"), UUID.randomUUID()));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return response;
    }

    private static String manufacturer(String code, String name) {
        return """
                {"code": "%s", "name": "%s"}""".formatted(code, name);
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo(code);
    }

    private static void assertTree(HttpResponse<String> response, String reason) {
        assertError(response, 422, "CATEGORY_TREE_INVALID");
        assertThat((String) JsonPath.read(response.body(), "$.reason")).isEqualTo(reason);
    }

    private List<String> actions(String entityType, long id) {
        return jdbc.queryForList("SELECT action FROM dbo.audit_log WHERE entity_type = ? AND entity_id = ? ORDER BY id",
                String.class, entityType, String.valueOf(id));
    }

    private static String code(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private static long id(HttpResponse<String> response) {
        return ((Number) JsonPath.read(response.body(), "$.id")).longValue();
    }

    private static long version(HttpResponse<String> response) {
        return ((Number) JsonPath.read(response.body(), "$.version")).longValue();
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private PharmaUserPrincipal user(Map<String, Set<AccessScope>> permissions) {
        return new PharmaUserPrincipal(0L, unique("catalog.user"), "User", null, true, false, false, permissions);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return send(asAdmin(request(API + path)).GET());
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        var builder = asAdmin(json(request(API + path)));
        return send(body.isEmpty() ? builder.POST(BodyPublishers.noBody()) : builder.POST(BodyPublishers.ofString(body)));
    }

    private HttpResponse<String> put(String path, String body) throws Exception {
        return send(asAdmin(json(request(API + path))).PUT(BodyPublishers.ofString(body)));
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