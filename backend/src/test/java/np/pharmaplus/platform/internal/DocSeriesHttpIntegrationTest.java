package np.pharmaplus.platform.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.calendar.FiscalYear;
import np.pharmaplus.shared.numbering.DocType;
import np.pharmaplus.shared.numbering.DocumentNumbers;
import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.support.OrganizationTestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Admin API for number series (ADR-019): create, preview, change only while unused, company-scoped access. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DocSeriesHttpIntegrationTest extends AbstractIntegrationTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired DocumentNumbers numbers;
    @Autowired TransactionTemplate tx;
    @Autowired BsCalendar calendar;
    @Autowired JdbcTemplate jdbc;

    @Test
    void createThenListShowsThisYearsNextNumber() throws Exception {
        long company = org().createCompany();

        var created = admin(post(series(company), """
                {"docType": "SALES_INVOICE", "pattern": "SI-{FY_SHORT}-{SEQ}", "seqWidth": 6}"""));

        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat(created.headers().firstValue("Location")).hasValueSatisfying(l -> assertThat(l).contains("/series/"));
        var list = admin(get(series(company)));
        assertThat((String) JsonPath.read(list.body(), "$[0].nextNumber")).isEqualTo("SI-" + shortYear() + "-000001");
        assertThat((Boolean) JsonPath.read(list.body(), "$[0].inUse")).isFalse();
        assertThat((Integer) JsonPath.read(list.body(), "$[0].issuedThisYear")).isZero();
    }

    @Test
    void aBranchSeriesShowsTheBranchName_andAnotherCompanysBranchIsNotFound() throws Exception {
        long company = org().createCompany();
        long branch = org().createBranch(company);
        long otherCompany = org().createCompany();
        long otherBranch = org().createBranch(otherCompany);

        var ok = admin(post(series(company), """
                {"branchId": %d, "docType": "SALES_INVOICE", "pattern": "B-{FY_SHORT}-{SEQ}", "seqWidth": 5}""".formatted(branch)));
        var foreign = admin(post(series(company), """
                {"branchId": %d, "docType": "SALES_INVOICE", "pattern": "B-{FY_SHORT}-{SEQ}", "seqWidth": 5}""".formatted(otherBranch)));

        assertThat(ok.statusCode()).isEqualTo(201);
        assertThat((String) JsonPath.read(ok.body(), "$.branchName")).contains("Test Branch");
        assertThat(foreign.statusCode()).isEqualTo(404);
    }

    @Test
    void duplicatesAndBadPatternsAreRejected() throws Exception {
        long company = org().createCompany();
        String body = """
                {"docType": "SALES_RETURN", "pattern": "CN-{FY_SHORT}-{SEQ}", "seqWidth": 5}""";
        admin(post(series(company), body));

        var duplicate = admin(post(series(company), body));
        var noYear = admin(post(series(company), """
                {"docType": "DELIVERY_CHALLAN", "pattern": "DC-{SEQ}", "seqWidth": 5}"""));
        var badType = admin(post(series(company), """
                {"docType": "NOT_A_TYPE", "pattern": "X-{FY}-{SEQ}", "seqWidth": 5}"""));

        assertThat(duplicate.statusCode()).isEqualTo(409);
        assertThat((String) JsonPath.read(duplicate.body(), "$.code")).isEqualTo("DUPLICATE_SERIES");
        assertThat(noYear.statusCode()).isEqualTo(422);
        assertThat((String) JsonPath.read(noYear.body(), "$.reason")).isEqualTo("FISCAL_YEAR_COUNT");
        assertThat(badType.statusCode()).isEqualTo(400);
    }

    @Test
    void theFormatCanChangeOnlyUntilTheFirstNumberIsIssued() throws Exception {
        long company = org().createCompany();
        var created = admin(post(series(company), """
                {"docType": "PURCHASE_RECEIPT", "pattern": "GRN-{FY_SHORT}-{SEQ}", "seqWidth": 5}"""));
        long id = ((Number) JsonPath.read(created.body(), "$.id")).longValue();

        var changed = admin(put(series(company) + "/" + id, """
                {"pattern": "GR-{FY}-{SEQ}", "seqWidth": 6, "version": %d}""".formatted(version(created))));
        assertThat(changed.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(changed.body(), "$.nextNumber")).isEqualTo("GR-" + label() + "-000001");

        tx.executeWithoutResult(s -> numbers.next(company, null, DocType.PURCHASE_RECEIPT, calendar.today()));

        var afterUse = admin(put(series(company) + "/" + id, """
                {"pattern": "X-{FY}-{SEQ}", "seqWidth": 6, "version": %d}""".formatted(version(changed))));
        assertThat(afterUse.statusCode()).isEqualTo(409);
        assertThat((String) JsonPath.read(afterUse.body(), "$.code")).isEqualTo("SERIES_IN_USE");

        var stale = admin(put(series(company) + "/" + id, """
                {"pattern": "X-{FY}-{SEQ}", "seqWidth": 6, "version": %d}""".formatted(version(created))));
        assertThat(stale.statusCode()).isEqualTo(409);

        var shown = admin(get(series(company) + "/" + id));
        assertThat((Boolean) JsonPath.read(shown.body(), "$.inUse")).isTrue();
        assertThat((Integer) JsonPath.read(shown.body(), "$.issuedThisYear")).isEqualTo(1);
    }

    @Test
    void creatingAndChangingAreAudited() throws Exception {
        long company = org().createCompany();
        var created = admin(post(series(company), """
                {"docType": "STOCK_TRANSFER", "pattern": "ST-{FY_SHORT}-{SEQ}", "seqWidth": 5}"""));
        String id = String.valueOf(((Number) JsonPath.read(created.body(), "$.id")).longValue());

        Map<String, Object> row = jdbc.queryForMap("""
                SELECT TOP 1 * FROM dbo.audit_log WHERE entity_type = 'DocSeries' AND entity_id = ? ORDER BY id DESC""", id);
        assertThat(row).containsEntry("action", "DOC_SERIES_CREATED");
        assertThat((String) row.get("after_json")).contains("ST-{FY_SHORT}-{SEQ}");
    }

    @Test
    void accessFollowsTheCompanyInTheUrl() throws Exception {
        long mine = org().createCompany();
        long theirs = org().createCompany();
        String owner = createSession(user(Map.of(PlatformAccessRules.NUMBERING_MANAGE, Set.of(AccessScope.company(mine)))), Map.of());
        String nobody = createSession(user(Map.of()), Map.of());

        assertThat(send(withSession(get(series(mine)), owner)).statusCode()).isEqualTo(200);
        assertThat(send(withSession(get(series(theirs)), owner)).statusCode()).isEqualTo(403);
        assertThat(send(withSession(get(series(mine)), nobody)).statusCode()).isEqualTo(403);
        assertThat(send(get(series(mine))).statusCode()).isEqualTo(401);
        assertThat(admin(get("/api/v1/numbering/anything")).statusCode()).isEqualTo(403);
        assertThat(admin(get("/api/v1/numbering/companies/abc/series")).statusCode()).isEqualTo(400);
    }

    // ---- helpers ----

    private OrganizationTestData org() {
        return new OrganizationTestData(port, this::asAdmin);
    }

    private static String series(long companyId) {
        return "/api/v1/numbering/companies/" + companyId + "/series";
    }

    private String label() {
        return FiscalYear.of(calendar.today()).label();
    }

    private String shortYear() {
        int start = FiscalYear.of(calendar.today()).startYear();
        return "%02d/%02d".formatted(start % 100, (start + 1) % 100);
    }

    private static int version(HttpResponse<String> response) {
        return ((Number) JsonPath.read(response.body(), "$.version")).intValue();
    }

    private PharmaUserPrincipal user(Map<String, Set<AccessScope>> permissions) {
        return new PharmaUserPrincipal(0L, unique("series.user"), "User", null, true, false, false, permissions);
    }

    private HttpRequest.Builder get(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
    }

    private HttpRequest.Builder post(String path, String json) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json").POST(BodyPublishers.ofString(json));
    }

    private HttpRequest.Builder put(String path, String json) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json").PUT(BodyPublishers.ofString(json));
    }

    private HttpResponse<String> admin(HttpRequest.Builder request) throws Exception {
        return send(asAdmin(request));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}