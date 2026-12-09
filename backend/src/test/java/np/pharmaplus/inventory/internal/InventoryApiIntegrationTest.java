package np.pharmaplus.inventory.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.support.OrganizationTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;   // ← same import as the other inventory tests
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Stock API: read models + access per location (company / branch / location scope). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InventoryApiIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kathmandu"));

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired StockService stock;
    @Autowired JdbcTemplate jdbc;

    private long company;
    private long branchA;
    private long shopA;
    private long shopB;
    private long product;
    private String productName;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        company = org.createCompany();
        branchA = org.createBranch(company);
        long branchB = org.createBranch(company);
        shopA = org.createLocation(company, branchA, "RETAIL_STORE", true);
        shopB = org.createLocation(company, branchB, "RETAIL_STORE", true);
        product = product();
        receive(shopA, "SOON", TODAY.plusMonths(1), "10");
        receive(shopA, "LATER", TODAY.plusYears(2), "30");
        receive(shopA, "GONE", LocalDate.of(2020, 1, 31), "2");
        receive(shopB, "OTHER", TODAY.plusYears(1), "99");
        long soon = jdbc.queryForObject("SELECT id FROM dbo.batch WHERE product_id = ? AND batch_no = 'SOON'", Long.class, product);
        stock.issue(new Issue(shopA, soon, Qty.of(4), MovementType.ISSUE, DocRef.of("TEST"), "sold"));
    }

    @Test
    void stockListSumsBatchesAndShowsTheNearestExpiry() throws Exception {
        var response = get(asAdmin(request("/stock?q=" + productName.substring(0, 6))));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(response.body(), "$.total")).isEqualTo(1);
        assertThat(((Number) JsonPath.read(response.body(), "$.items[0].onHand")).intValue()).isEqualTo(38);   // 6 + 30 + 2
        assertThat((Integer) JsonPath.read(response.body(), "$.items[0].batchCount")).isEqualTo(3);
        assertThat((String) JsonPath.read(response.body(), "$.items[0].expiryState")).isEqualTo("EXPIRED");      // GONE
        assertThat((Integer) JsonPath.read(get(asAdmin(request("/stock?q=no-such-thing"))).body(), "$.total")).isZero();
    }

    @Test
    void batchesInFefoOrder_andNearExpiryListIncludesExpired() throws Exception {
        List<String> batches = JsonPath.read(get(asAdmin(request("/products/" + product + "/batches"))).body(), "$[*].batchNo");
        assertThat(batches).containsExactly("GONE", "SOON", "LATER");

        var expiring = get(asAdmin(request("/near-expiry")));
        List<String> states = JsonPath.read(expiring.body(), "$.items[*].expiryState");
        List<String> names = JsonPath.read(expiring.body(), "$.items[*].batchNo");
        assertThat(names).containsExactly("GONE", "SOON");                       // LATER is 2 years away
        assertThat(states).containsExactly("EXPIRED", "NEAR_EXPIRY");
    }

    @Test
    void stockCardIsNewestFirstWithTheBatchBalance() throws Exception {
        var card = get(asAdmin(request("/products/" + product + "/card")));

        List<String> types = JsonPath.read(card.body(), "$.items[*].type");
        assertThat(types).containsExactly("ISSUE", "OPENING", "OPENING", "OPENING");
        assertThat(((Number) JsonPath.read(card.body(), "$.items[0].batchBalanceAfter")).intValue()).isEqualTo(6);
        assertThat((String) JsonPath.read(card.body(), "$.items[0].reason")).isEqualTo("sold");
        assertThat((String) JsonPath.read(card.body(), "$.items[0].at")).isNotBlank();
    }

    @Test
    void fefoPlanOverHttp() throws Exception {
        var plan = get(asAdmin(request("/products/" + product + "/fefo?qty=8")));

        assertThat((Boolean) JsonPath.read(plan.body(), "$.complete")).isTrue();
        List<String> batches = JsonPath.read(plan.body(), "$.lines[*].batchNo");
        assertThat(batches).containsExactly("SOON", "LATER");                    // GONE is expired: never offered
    }

    @Test
    void accessFollowsTheLocationsCompanyBranchAndLocation() throws Exception {
        String branchCashier = session(Map.of("inventory.read", Set.of(AccessScope.branch(branchA))));
        String locationUser = session(Map.of("inventory.read", Set.of(AccessScope.location(shopA))));
        String companyManager = session(Map.of("inventory.read", Set.of(AccessScope.company(company))));
        String otherCompany = session(Map.of("inventory.read", Set.of(AccessScope.company(company + 100000))));
        String nobody = session(Map.of());

        assertThat(get(withSession(request("/stock"), branchCashier)).statusCode()).isEqualTo(200);
        assertThat(getAt(shopB, "/stock", branchCashier).statusCode()).isEqualTo(403);       // other branch
        assertThat(get(withSession(request("/stock"), locationUser)).statusCode()).isEqualTo(200);
        assertThat(getAt(shopB, "/stock", locationUser).statusCode()).isEqualTo(403);
        assertThat(getAt(shopB, "/stock", companyManager).statusCode()).isEqualTo(200);
        assertThat(get(withSession(request("/stock"), otherCompany)).statusCode()).isEqualTo(403);
        assertThat(get(withSession(request("/stock"), nobody)).statusCode()).isEqualTo(403);
        assertThat(get(request("/stock")).statusCode()).isEqualTo(401);
        assertThat(getAt(999_999_999L, "/stock", companyManager).statusCode()).isEqualTo(403);   // unknown location
        assertThat(get(asAdmin(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/inventory/nothing"))))
                .statusCode()).isEqualTo(403);
    }

    @Test
    void badQuantitiesAreRejectedNot500() throws Exception {
        assertThat(get(asAdmin(request("/products/" + product + "/fefo?qty=-1"))).statusCode()).isBetween(400, 422);
        assertThat(get(asAdmin(request("/products/" + product + "/fefo?qty=abc"))).statusCode()).isBetween(400, 422);
    }

    @Test
    void locationListShowsOnlyWhatTheScopeCovers() throws Exception {
        String branchCashier = session(Map.of("inventory.read", Set.of(AccessScope.branch(branchA))));
        String companyManager = session(Map.of("inventory.read", Set.of(AccessScope.company(company))));
        String nobody = session(Map.of());

        List<Long> cashierSees = locationIds(branchCashier);
        assertThat(cashierSees).contains(shopA).doesNotContain(shopB);
        assertThat(locationIds(companyManager)).contains(shopA, shopB);
        assertThat(get(withSession(locationsRequest(), nobody)).statusCode()).isEqualTo(403);
        assertThat(get(locationsRequest()).statusCode()).isEqualTo(401);
    }

    @Test
    void malformedLocationIdIsABadRequest() throws Exception {
        var response = get(asAdmin(HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/api/v1/inventory/locations/abc/stock"))));
        assertThat(response.statusCode()).isEqualTo(400);
    }

    private HttpRequest.Builder locationsRequest() {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/inventory/locations"));
    }

    private List<Long> locationIds(String session) throws Exception {
        var response = get(withSession(locationsRequest(), session));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        List<Number> ids = JsonPath.read(response.body(), "$[*].id");
        return ids.stream().map(Number::longValue).toList();
    }

    // ---- helpers ----

    private void receive(long location, String batchNo, LocalDate expiry, String qty) {
        stock.receive(new Receive(location, product, batchNo, null, expiry, Qty.of(qty), MovementType.OPENING,
                DocRef.of("TEST"), null));
    }

    private String session(Map<String, Set<AccessScope>> permissions) {
        return createSession(new PharmaUserPrincipal(0L, unique("inv.user"), "User", null, true, false, false, permissions),
                Map.of());
    }

    private HttpRequest.Builder request(String path) {
        return requestAt(shopA, path);
    }

    private HttpRequest.Builder requestAt(long location, String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/inventory/locations/" + location + path));
    }

    private HttpResponse<String> getAt(long location, String path, String session) throws Exception {
        return get(withSession(requestAt(location, path), session));
    }

    private HttpResponse<String> get(HttpRequest.Builder request) throws Exception {
        return http.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private long product() {
        String code = "API-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        productName = "Stockol " + code;
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', 0, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, productName);
        return jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
    }
}