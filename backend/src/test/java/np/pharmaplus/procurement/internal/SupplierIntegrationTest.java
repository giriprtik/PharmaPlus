package np.pharmaplus.procurement.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/** Supplier master over HTTP: normalising, uniqueness (code, PAN), versions, active filter, access. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SupplierIntegrationTest extends AbstractIntegrationTest {

    private static final String API = "/api/v1/procurement/suppliers";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;

    @Test
    void createsWithNormalisedCodePanAndEmail() throws Exception {
        String code = code();
        String pan = pan();
        var created = admin("POST", "", body(code.toLowerCase(Locale.ROOT), "Himal Pharma Distributors",
                pan.substring(0, 3) + " " + pan.substring(3, 6) + "-" + pan.substring(6), "Sales@Himal.example"));

        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(created.body(), "$.code")).isEqualTo(code);
        assertThat((String) JsonPath.read(created.body(), "$.panVatNo")).isEqualTo(pan);
        assertThat((String) JsonPath.read(created.body(), "$.email")).isEqualTo("sales@himal.example");
        assertThat((Boolean) JsonPath.read(created.body(), "$.active")).isTrue();
    }

    @Test
    void codeAndPanAreUnique_badFormatsAre422() throws Exception {
        String pan = pan();
        assertThat(admin("POST", "", body(code(), "A", pan, null)).statusCode()).isEqualTo(201);

        var samePan = admin("POST", "", body(code(), "B", pan, null));
        assertThat(samePan.statusCode()).isEqualTo(409);
        assertThat(samePan.body()).contains("DUPLICATE_PAN");

        var badPan = admin("POST", "", body(code(), "C", "12345", null));
        assertThat(badPan.statusCode()).isEqualTo(422);
        assertThat(badPan.body()).contains("SUPPLIER_INVALID").contains("panVatNo");
        assertThat(admin("POST", "", body("a b", "D", pan(), null)).statusCode()).isEqualTo(422);
        assertThat(admin("POST", "", body(code(), "E", pan(), "not-an-email")).statusCode()).isEqualTo(422);
    }

    @Test
    void updateNeedsTheCurrentVersion_deactivatedSuppliersLeaveActiveSearches() throws Exception {
        String name = "Sagarmatha Meds " + UUID.randomUUID().toString().substring(0, 6);
        var created = admin("POST", "", body(code(), name, pan(), null));
        long id = ((Number) JsonPath.read(created.body(), "$.id")).longValue();
        String pan = JsonPath.read(created.body(), "$.panVatNo");

        var updated = admin("PUT", "/" + id, """
                {"name":"%s Ltd","panVatNo":"%s","phone":"01-4412345","version":0}""".formatted(name, pan));
        assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
        assertThat(admin("PUT", "/" + id, """
                {"name":"x","panVatNo":"%s","version":0}""".formatted(pan)).statusCode()).isEqualTo(409);

        assertThat(total(admin("GET", "?active=true&q=" + name.replace(" ", "%20"), null))).isEqualTo(1);
        assertThat(admin("POST", "/" + id + "/deactivate", "").statusCode()).isEqualTo(200);
        assertThat(total(admin("GET", "?active=true&q=" + name.replace(" ", "%20"), null))).isZero();
        assertThat(total(admin("GET", "?q=" + pan, null))).isEqualTo(1);              // search by PAN
    }

    @Test
    void readersReadManagersManage() throws Exception {
        Set<AccessScope> branch = Set.of(AccessScope.branch(1L));
        String reader = session(Map.of("procurement.read", branch));
        String manager = session(Map.of("procurement.read", branch, "procurement.supplier.manage", branch));
        String nobody = session(Map.of());

        assertThat(send("GET", "", null, reader).statusCode()).isEqualTo(200);
        assertThat(send("POST", "", body(code(), "R", pan(), null), reader).statusCode()).isEqualTo(403);
        assertThat(send("POST", "", body(code(), "M", pan(), null), manager).statusCode()).isEqualTo(201);
        assertThat(send("GET", "", null, nobody).statusCode()).isEqualTo(403);
        assertThat(http.send(HttpRequest.newBuilder(URI.create(base(""))).GET().build(),
                HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
    }

    // ---- helpers ----

    private static String body(String code, String name, String pan, String email) {
        return """
                {"code":"%s","name":"%s","panVatNo":"%s"%s}""".formatted(code, name, pan,
                email == null ? "" : ",\"email\":\"" + email + "\"");
    }

    private static String code() {
        return "SUP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private static String pan() {
        return "%09d".formatted(ThreadLocalRandom.current().nextInt(100_000_000, 1_000_000_000));
    }

    private static int total(HttpResponse<String> response) {
        return JsonPath.read(response.body(), "$.total");
    }

    private String base(String path) {
        return "http://localhost:" + port + API + path;
    }

    private HttpRequest.Builder request(String method, String path, String body) {
        return HttpRequest.newBuilder(URI.create(base(path))).header("Content-Type", "application/json")
                .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body));
    }

    private HttpResponse<String> admin(String method, String path, String body) throws Exception {
        return http.send(asAdmin(request(method, path, body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> send(String method, String path, String body, String session) throws Exception {
        return http.send(withSession(request(method, path, body), session).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String session(Map<String, Set<AccessScope>> permissions) {
        return createSession(new PharmaUserPrincipal(0L, unique("proc"), "Proc", null, true, false, false, permissions),
                Map.of());
    }
}