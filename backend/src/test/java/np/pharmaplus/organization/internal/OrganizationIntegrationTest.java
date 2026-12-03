package np.pharmaplus.organization.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Every organization rule, tested through real HTTP against a real SQL Server.
 * Mirrors the Step 3 live walkthrough (Parts A and B) and its four findings.
 *
 * Tests share one database: each test creates its OWN data with unique codes/PANs,
 * and never depends on another test or on run order.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OrganizationIntegrationTest extends AbstractIntegrationTest {

    private static final String COMPANIES = "/api/v1/companies";
    private static final AtomicInteger SEQ = new AtomicInteger();

    @Value("${local.server.port}")
    int port;

    @Autowired
    JdbcTemplate jdbc;   // logged in as pp_app, like the running app

    private final HttpClient http = HttpClient.newHttpClient();

    // ===================================================================== happy path

    @Test
    void createCompany_returns201WithLocation_normalisedCode_andAuditFields() throws Exception {
        String code = uniqueCode("CO");
        HttpResponse<String> res = post(COMPANIES, companyJson("  " + code.toLowerCase(Locale.ROOT) + " ", uniquePan()));

        assertThat(res.statusCode()).isEqualTo(201);
        long id = id(res);
        assertThat(res.headers().firstValue("Location")).hasValue("http://localhost:" + port + COMPANIES + "/" + id);
        assertThat(str(res, "$.code")).isEqualTo(code);              // trimmed + upper-cased
        assertThat(num(res, "$.version")).isZero();
        assertThat(str(res, "$.createdBy")).isEqualTo("test.admin");
        assertThat(str(res, "$.createdAt")).isNotBlank();
    }

    @Test
    void timestampsInResponsesEqualWhatIsStored() throws Exception {
        // Regression (live walkthrough): microsecond clock vs DATETIME2(3) gave different values on re-read.
        HttpResponse<String> created = post(COMPANIES, companyJson(uniqueCode("TS"), uniquePan()));
        HttpResponse<String> reread = get(company(id(created)));

        assertThat(str(reread, "$.createdAt")).isEqualTo(str(created, "$.createdAt"));
    }

    // ===================================================================== duplicates and validation

    @Test
    void duplicateCompanyCode_ignoringCase_is409WithStableCode() throws Exception {
        String code = uniqueCode("DUP");
        assertThat(post(COMPANIES, companyJson(code, uniquePan())).statusCode()).isEqualTo(201);

        HttpResponse<String> res = post(COMPANIES, companyJson(code.toLowerCase(Locale.ROOT), uniquePan()));

        assertThat(res.statusCode()).isEqualTo(409);
        assertThat(str(res, "$.code")).isEqualTo("DUPLICATE_CODE");   // regression: was overwritten by a detail key
        assertThat(str(res, "$.conflictingCode")).isEqualTo(code);
    }

    @Test
    void duplicatePan_is409() throws Exception {
        String pan = uniquePan();
        assertThat(post(COMPANIES, companyJson(uniqueCode("PA"), pan)).statusCode()).isEqualTo(201);

        HttpResponse<String> res = post(COMPANIES, companyJson(uniqueCode("PB"), pan));

        assertThat(res.statusCode()).isEqualTo(409);
        assertThat(str(res, "$.code")).isEqualTo("DUPLICATE_PAN");
    }

    @Test
    void invalidCompany_is400ListingEveryBadField() throws Exception {
        HttpResponse<String> res = post(COMPANIES, """
                {"code": "x", "name": "", "panVatNo": "12AB", "email": "not-an-email"}
                """);

        assertThat(res.statusCode()).isEqualTo(400);
        assertThat(str(res, "$.code")).isEqualTo("VALIDATION_FAILED");
        List<String> fields = JsonPath.read(res.body(), "$.errors[*].field");
        assertThat(fields).contains("code", "name", "panVatNo", "email");
    }

    // ===================================================================== updates

    @Test
    void staleVersion_is409_andDoesNotOverwrite() throws Exception {
        long id = createCompany();
        assertThat(put(company(id), updateCompanyJson("Name A", true, 0)).statusCode()).isEqualTo(200);

        HttpResponse<String> stale = put(company(id), updateCompanyJson("Name B", true, 0));

        assertThat(stale.statusCode()).isEqualTo(409);
        assertThat(str(stale, "$.code")).isEqualTo("CONCURRENT_MODIFICATION");
        assertThat(num(stale, "$.currentVersion")).isEqualTo(1);
        assertThat(str(get(company(id)), "$.name")).isEqualTo("Name A");
    }

    @Test
    void missingActive_is400_neverASilentDeactivation() throws Exception {
        long id = createCompany();

        HttpResponse<String> res = put(company(id), """
                {"name": "No active field", "version": 0}
                """);

        assertThat(res.statusCode()).isEqualTo(400);
        List<String> fields = JsonPath.read(res.body(), "$.errors[*].field");
        assertThat(fields).contains("active");
        assertThat((Boolean) JsonPath.read(get(company(id)).body(), "$.active")).isTrue();
    }

    @Test
    void put_clearsOmittedOptionalFields() throws Exception {
        // Documents PUT semantics (live walkthrough B6): omitted optional fields become null.
        HttpResponse<String> created = post(COMPANIES, """
                {"code": "%s", "name": "With phone", "panVatNo": "%s", "phone": "+977 1-4412345"}
                """.formatted(uniqueCode("PUT"), uniquePan()));
        long id = id(created);
        assertThat(str(created, "$.phone")).isEqualTo("+977 1-4412345");

        HttpResponse<String> updated = put(company(id), updateCompanyJson("With phone", true, 0));

        assertThat(updated.statusCode()).isEqualTo(200);
        assertThat((Object) JsonPath.read(updated.body(), "$.phone")).isNull();
    }

    // ===================================================================== hierarchy rules

    @Test
    void branchOfAnotherCompany_is404() throws Exception {
        long companyA = createCompany();
        long branchOfA = createBranch(companyA);
        long companyB = createCompany();

        HttpResponse<String> res = get(branch(companyB, branchOfA));

        assertThat(res.statusCode()).isEqualTo(404);
        assertThat(str(res, "$.code")).isEqualTo("NOT_FOUND");
    }

    @Test
    void branchUnderInactiveCompany_is422() throws Exception {
        long companyId = createCompany();
        assertThat(put(company(companyId), updateCompanyJson("Closed Co", false, 0)).statusCode()).isEqualTo(200);

        HttpResponse<String> res = post(branches(companyId), branchJson(uniqueCode("BR")));

        assertThat(res.statusCode()).isEqualTo(422);
        assertThat(str(res, "$.code")).isEqualTo("PARENT_INACTIVE");
    }

    @Test
    void deactivatingCompanyWithActiveBranches_is422() throws Exception {
        long companyId = createCompany();
        createBranch(companyId);

        HttpResponse<String> res = put(company(companyId), updateCompanyJson("Still has branches", false, 0));

        assertThat(res.statusCode()).isEqualTo(422);
        assertThat(str(res, "$.code")).isEqualTo("HAS_ACTIVE_CHILDREN");
    }

    @Test
    void deactivatingBranchWithActiveLocations_is422() throws Exception {
        long companyId = createCompany();
        long branchId = createBranch(companyId);
        createLocation(companyId, branchId, "RETAIL_STORE", true);

        HttpResponse<String> res = put(branch(companyId, branchId), """
                {"name": "Still has locations", "active": false, "version": 0}
                """);

        assertThat(res.statusCode()).isEqualTo(422);
        assertThat(str(res, "$.code")).isEqualTo("HAS_ACTIVE_CHILDREN");
    }

    // ===================================================================== sale rules

    @Test
    void quarantineLocationCannotAllowSale_is422() throws Exception {
        long companyId = createCompany();
        long branchId = createBranch(companyId);

        HttpResponse<String> res = post(locations(companyId, branchId), locationJson(uniqueCode("QZ"), "QUARANTINE", true));

        assertThat(res.statusCode()).isEqualTo(422);
        assertThat(str(res, "$.code")).isEqualTo("SALE_NOT_ALLOWED");
        assertThat(str(res, "$.locationType")).isEqualTo("QUARANTINE");
    }

    @Test
    void inactiveLocationCannotAllowSale_is422() throws Exception {
        long companyId = createCompany();
        long branchId = createBranch(companyId);
        long locationId = createLocation(companyId, branchId, "RETAIL_STORE", true);

        HttpResponse<String> res = put(location(companyId, branchId, locationId), """
                {"name": "Shelf", "allowsSale": true, "active": false, "version": 0}
                """);

        assertThat(res.statusCode()).isEqualTo(422);
        assertThat(str(res, "$.code")).isEqualTo("SALE_NOT_ALLOWED");
    }

    // ===================================================================== error format

    @Test
    void springMvcErrorsHaveACode_andNoFrameworkWording() throws Exception {
        // Regression (live walkthrough): Spring's own errors had no "code" and said "No static resource".
        HttpResponse<String> badId = get(COMPANIES + "/abc");
        assertThat(badId.statusCode()).isEqualTo(400);
        assertThat(str(badId, "$.code")).isEqualTo("BAD_REQUEST");

        HttpResponse<String> unknownUrl = get("/no-such-endpoint");
        assertThat(unknownUrl.statusCode()).isEqualTo(404);
        assertThat(str(unknownUrl, "$.code")).isEqualTo("NOT_FOUND");
        assertThat(unknownUrl.body()).doesNotContain("static resource");
    }

    // ===================================================================== database backstops (as pp_app)

    @Test
    void appLoginCannotDeleteMasterData() throws Exception {
        long companyId = createCompany();

        assertThatThrownBy(() -> jdbc.update("DELETE FROM company WHERE id = ?", companyId))
                .rootCause()
                .hasMessageContaining("DELETE permission was denied");
    }

    @Test
    void databaseRejectsInvalidRowsEvenWithoutJava() throws Exception {
        long branchId = createBranch(createCompany());

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO company(code, name, pan_vat_no, created_at, created_by, updated_at, updated_by)
                VALUES ('lower', 'Bypass', ?, SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test')
                """, uniquePan()))
                .rootCause()
                .hasMessageContaining("ck_company_code");

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO location(branch_id, code, name, location_type, allows_sale, created_at, created_by, updated_at, updated_by)
                VALUES (?, 'QZX', 'Cage', 'QUARANTINE', 1, SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test')
                """, branchId))
                .rootCause()
                .hasMessageContaining("ck_location_no_sale_from_blocked");
    }

    @Test
    void companyUpdateIsAuditedWithBeforeAndAfter() throws Exception {
        long companyId = createCompany();
        HttpResponse<String> current = get(company(companyId));
        String oldName = str(current, "$.name");
        String newName = "Renamed " + uniqueCode("AUD");

        HttpResponse<String> updated = put(company(companyId),
                updateCompanyJson(newName, true, num(current, "$.version")));
        assertThat(updated.statusCode()).isEqualTo(200);

        Map<String, Object> row = jdbc.queryForMap("""
                SELECT TOP 1 * FROM dbo.audit_log WHERE entity_type = 'Company' AND entity_id = ? ORDER BY id DESC""",
                String.valueOf(companyId));
        assertThat(row).containsEntry("action", "COMPANY_UPDATED");
        assertThat((String) row.get("before_json")).contains(oldName).doesNotContain(newName);
        assertThat((String) row.get("after_json")).contains(newName);
        assertThat((String) row.get("after_json")).doesNotContain("\"version\"");   // technical fields dropped
    }

    // ===================================================================== helpers: data

    private long createCompany() throws Exception {
        HttpResponse<String> res = post(COMPANIES, companyJson(uniqueCode("CO"), uniquePan()));
        assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
        return id(res);
    }

    private long createBranch(long companyId) throws Exception {
        HttpResponse<String> res = post(branches(companyId), branchJson(uniqueCode("BR")));
        assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
        return id(res);
    }

    private long createLocation(long companyId, long branchId, String type, boolean allowsSale) throws Exception {
        HttpResponse<String> res = post(locations(companyId, branchId), locationJson(uniqueCode("LO"), type, allowsSale));
        assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
        return id(res);
    }

    private static String companyJson(String code, String pan) {
        return """
                {"code": "%s", "name": "Test Company", "panVatNo": "%s"}
                """.formatted(code, pan);
    }

    private static String updateCompanyJson(String name, boolean active, int version) {
        return """
                {"name": "%s", "active": %s, "version": %d}
                """.formatted(name, active, version);
    }

    private static String branchJson(String code) {
        return """
                {"code": "%s", "name": "Test Branch"}
                """.formatted(code);
    }

    private static String locationJson(String code, String type, boolean allowsSale) {
        return """
                {"code": "%s", "name": "Test Location", "type": "%s", "allowsSale": %s}
                """.formatted(code, type, allowsSale);
    }

    /** Unique per test run: "CO-1", "CO-2" ... (codes are 2-20 chars). */
    private static String uniqueCode(String prefix) {
        return prefix + "-" + SEQ.incrementAndGet();
    }

    /** Unique 9-digit PAN per test run. */
    private static String uniquePan() {
        return String.valueOf(700_000_000 + SEQ.incrementAndGet());
    }

    // ===================================================================== helpers: URLs

    private static String company(long c)                      { return COMPANIES + "/" + c; }
    private static String branches(long c)                     { return company(c) + "/branches"; }
    private static String branch(long c, long b)               { return branches(c) + "/" + b; }
    private static String locations(long c, long b)            { return branch(c, b) + "/locations"; }
    private static String location(long c, long b, long l)     { return locations(c, b) + "/" + l; }

    // ===================================================================== helpers: HTTP + JSON

    private HttpResponse<String> get(String path) throws Exception  { return send("GET", path, null); }
    private HttpResponse<String> post(String path, String json) throws Exception { return send("POST", path, json); }
    private HttpResponse<String> put(String path, String json) throws Exception  { return send("PUT", path, json); }

    private HttpResponse<String> send(String method, String path, String json) throws Exception {
        HttpRequest request = asAdmin(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)))
                .header("Content-Type", "application/json")
                .method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static long id(HttpResponse<String> res) {
        return ((Number) JsonPath.read(res.body(), "$.id")).longValue();
    }

    private static String str(HttpResponse<String> res, String jsonPath) {
        return JsonPath.read(res.body(), jsonPath);
    }

    private static int num(HttpResponse<String> res, String jsonPath) {
        return ((Number) JsonPath.read(res.body(), jsonPath)).intValue();
    }
}