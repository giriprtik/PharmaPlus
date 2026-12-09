package np.pharmaplus.procurement.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.support.OrganizationTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/** Purchase orders over HTTP: amounts, numbering, status flow, pack/product checks, versions, location scope. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PurchaseOrderIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;

    private long shop;
    private long otherShop;
    private long supplier;
    private long exempt;          // medicine, VAT exempt
    private long exemptBox;       // 100 tablets
    private long taxable;         // VAT standard
    private long taxablePack;     // 1 unit
    private String manager;
    private String reader;
    private String elsewhere;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long branch = org.createBranch(company);
        shop = org.createLocation(company, branch, "WAREHOUSE", false);
        long otherBranch = org.createBranch(company);
        otherShop = org.createLocation(company, otherBranch, "WAREHOUSE", false);
        jdbc.update("""
                INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                VALUES (?, NULL, 'PURCHASE_ORDER', 'PO-{FY_SHORT}-{SEQ}', 4, %s)""".formatted(AUDIT), company);
        supplier = supplier(true);
        exempt = product("EXEMPT");
        exemptBox = pack(exempt, "Box", 100);
        taxable = product("STANDARD");
        taxablePack = pack(taxable, "Bottle", 1);
        Set<AccessScope> mine = Set.of(AccessScope.branch(branch));
        manager = session(Map.of("procurement.read", mine, "procurement.order.manage", mine));
        reader = session(Map.of("procurement.read", mine));
        elsewhere = session(Map.of("procurement.read", Set.of(AccessScope.branch(otherBranch)),
                "procurement.order.manage", Set.of(AccessScope.branch(otherBranch))));
    }

    @Test
    void draftShowsAmounts_orderingNumbersAndLocksIt() throws Exception {
        var draft = send("POST", shop, "", order(supplier, line(exempt, exemptBox, "10", "1", "250", null),
                line(taxable, taxablePack, "3", null, "99.99", "10")), manager);
        assertThat(draft.statusCode()).as(draft.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(draft.body(), "$.status")).isEqualTo("DRAFT");
        assertThat(num(draft, "$.totals.net")).isEqualTo("2769.97");          // 2500.00 + 269.97
        assertThat(num(draft, "$.totals.vat")).isEqualTo("35.10");            // taxable line only
        assertThat(num(draft, "$.totals.total")).isEqualTo("2805.07");
        assertThat((String) JsonPath.read(draft.body(), "$.lines[0].packName")).isEqualTo("Box");

        long id = id(draft);
        var ordered = send("POST", shop, "/" + id + "/order", version(draft), manager);
        assertThat(ordered.statusCode()).as(ordered.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(ordered.body(), "$.docNo")).startsWith("PO-");
        assertThat((String) JsonPath.read(ordered.body(), "$.orderDate")).isNotBlank();

        var edit = send("PUT", shop, "/" + id, update(ordered, supplier, line(exempt, exemptBox, "1", null, "1", null)), manager);
        assertThat(edit.statusCode()).isEqualTo(409);
        assertThat(edit.body()).contains("PURCHASE_ORDER_STATE");
    }

    @Test
    void packsMustBelongToTheProduct_andTheSupplierMustBeActive() throws Exception {
        var wrongPack = send("POST", shop, "", order(supplier, line(taxable, exemptBox, "1", null, "1", null)), manager);
        assertThat(wrongPack.statusCode()).isEqualTo(422);
        assertThat(wrongPack.body()).contains("PACK_NOT_FOR_PRODUCT").contains("\"line\":1");

        var inactive = send("POST", shop, "", order(supplier(false), line(exempt, exemptBox, "1", null, "1", null)), manager);
        assertThat(inactive.statusCode()).isEqualTo(422);
        assertThat(inactive.body()).contains("SUPPLIER_INACTIVE");

        var nothing = send("POST", shop, "", order(supplier, line(exempt, exemptBox, "0", "0", "1", null)), manager);
        assertThat(nothing.body()).contains("NOTHING_RECEIVED");
    }

    @Test
    void cancelBeforeReceiving_closeOnlyWhenPartlyReceived_staleVersionIs409() throws Exception {
        var draft = send("POST", shop, "", order(supplier, line(exempt, exemptBox, "1", null, "1", null)), manager);
        long id = id(draft);
        var edited = send("PUT", shop, "/" + id, update(draft, supplier, line(exempt, exemptBox, "2", null, "1", null)), manager);
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat(send("PUT", shop, "/" + id, update(draft, supplier, line(exempt, exemptBox, "3", null, "1", null)), manager)
                .statusCode()).isEqualTo(409);                                   // the version from before the edit

        var ordered = send("POST", shop, "/" + id + "/order", version(edited), manager);
        assertThat(send("POST", shop, "/" + id + "/close", version(ordered), manager).statusCode()).isEqualTo(409);
        var cancelled = send("POST", shop, "/" + id + "/cancel", version(ordered), manager);
        assertThat((String) JsonPath.read(cancelled.body(), "$.status")).isEqualTo("CANCELLED");
    }

    @Test
    void accessFollowsTheReceivingLocation() throws Exception {
        var draft = send("POST", shop, "", order(supplier, line(exempt, exemptBox, "1", null, "1", null)), manager);
        long id = id(draft);

        assertThat(send("GET", shop, "/" + id, null, reader).statusCode()).isEqualTo(200);
        assertThat(send("POST", shop, "", order(supplier, line(exempt, exemptBox, "1", null, "1", null)), reader)
                .statusCode()).isEqualTo(403);
        assertThat(send("GET", shop, "/" + id, null, elsewhere).statusCode()).isEqualTo(403);
        assertThat(send("GET", otherShop, "/" + id, null, elsewhere).statusCode()).isEqualTo(404);   // not its location
    }

    // ---- helpers ----

    private static String line(long product, long pack, String qty, String free, String rate, String discount) {
        return """
                {"productId":%d,"packUnitId":%d,"qty":%s,"freeQty":%s,"rate":%s,"discountPercent":%s}"""
                .formatted(product, pack, qty, free == null ? "null" : free, rate, discount == null ? "null" : discount);
    }

    private static String order(long supplierId, String... lines) {
        return "{\"supplierId\":%d,\"lines\":[%s]}".formatted(supplierId, String.join(",", lines));
    }

    private static String update(HttpResponse<String> current, long supplierId, String... lines) {
        return "{\"supplierId\":%d,\"version\":%d,\"lines\":[%s]}".formatted(supplierId,
                ((Number) JsonPath.read(current.body(), "$.version")).longValue(), String.join(",", lines));
    }

    private static String version(HttpResponse<String> r) {
        return "{\"version\":%d}".formatted(((Number) JsonPath.read(r.body(), "$.version")).longValue());
    }

    private static long id(HttpResponse<String> r) {
        return ((Number) JsonPath.read(r.body(), "$.id")).longValue();
    }

    private static String num(HttpResponse<String> r, String path) {
        return new java.math.BigDecimal(String.valueOf((Object) JsonPath.read(r.body(), path))).setScale(2).toPlainString();
    }

    private HttpResponse<String> send(String method, long location, String path, String body, String session) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(
                        "http://localhost:" + port + "/api/v1/procurement/locations/" + location + "/orders" + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body));
        return http.send(withSession(request, session).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String session(Map<String, Set<AccessScope>> permissions) {
        return createSession(new PharmaUserPrincipal(0L, unique("po"), "PO", null, true, false, false, permissions), Map.of());
    }

    private long supplier(boolean active) {
        String code = "SUP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String pan = "%09d".formatted(ThreadLocalRandom.current().nextInt(100_000_000, 1_000_000_000));
        jdbc.update("""
                INSERT INTO dbo.supplier (code, name, pan_vat_no, is_active, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, ?, %s)""".formatted(AUDIT), code, "Supplier " + code, pan, active);
        return jdbc.queryForObject("SELECT id FROM dbo.supplier WHERE code = ?", Long.class, code);
    }

    private long product(String vat) {
        String code = "POP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), ?, 0, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Orderol " + code, vat);
        long id = jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
        jdbc.update("""
                INSERT INTO dbo.pack_unit (product_id, name, base_qty, is_base, sellable, purchasable, is_default_sale,
                                           is_default_purchase, is_active, created_at, created_by, updated_at, updated_by)
                VALUES (?, 'Tablet', 1, 1, 1, 0, 1, 0, 1, %s)""".formatted(AUDIT), id);
        return id;
    }

    private long pack(long product, String name, int size) {
        jdbc.update("""
                INSERT INTO dbo.pack_unit (product_id, name, base_qty, is_base, sellable, purchasable, is_default_sale,
                                           is_default_purchase, is_active, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, 0, 0, 1, 0, 1, 1, %s)""".formatted(AUDIT), product, name, size);
        return jdbc.queryForObject("SELECT id FROM dbo.pack_unit WHERE product_id = ? AND name = ?", Long.class, product, name);
    }
}