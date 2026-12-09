package np.pharmaplus.inventory.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.support.OrganizationTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Opening stock + adjustments over HTTP: four eyes, numbering, all-or-nothing posting, location isolation. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StockDocumentIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final LocalDate EXPIRY = LocalDate.now(ZoneId.of("Asia/Kathmandu")).plusYears(2);

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired StockService stock;

    private long shop;
    private long otherShop;
    private long product;
    private String ram;
    private String sita;
    private String viewer;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long branch = org.createBranch(company);
        shop = org.createLocation(company, branch, "RETAIL_STORE", true);
        otherShop = org.createLocation(company, branch, "RETAIL_STORE", true);
        series(company, "STOCK_OPENING", "OPN-{FY_SHORT}-{SEQ}");
        series(company, "STOCK_ADJUSTMENT", "ADJ-{FY_SHORT}-{SEQ}");
        product = product();
        Set<AccessScope> here = Set.of(AccessScope.company(company));
        ram = session("ram", Map.of("inventory.read", here, "inventory.adjust", here));
        sita = session("sita", Map.of("inventory.read", here, "inventory.adjust", here));
        viewer = session("viewer", Map.of("inventory.read", here));
    }

    @Test
    void openingPostsWithOnePerson_andClosesAfterTheFirstRealMovement() throws Exception {
        long id = postOpening("OP1", 10);

        var doc = send("GET", shop, "/" + id, null, ram);
        assertThat((String) JsonPath.read(doc.body(), "$.status")).isEqualTo("POSTED");
        assertThat((String) JsonPath.read(doc.body(), "$.docNo")).startsWith("OPN-");
        assertThat(onHand("OP1")).isEqualTo(10);
        assertThat((String) JsonPath.read(doc.body(), "$.lines[0].productName")).startsWith("Docol ");

        stock.issue(new Issue(shop, batchId("OP1"), Qty.of(1), MovementType.ISSUE, DocRef.of("TEST"), "sold"));
        var late = send("POST", shop, "", opening("OP2", 5), ram);
        var posted = send("POST", shop, "/" + id(late) + "/post", version(late), ram);
        assertThat(posted.statusCode()).as(posted.body()).isEqualTo(422);
        assertThat(posted.body()).contains("OPENING_CLOSED");
    }

    @Test
    void anAdjustmentIsPostedOnlyByASecondPerson() throws Exception {
        postOpening("OP1", 10);
        var draft = send("POST", shop, "", adjustment(batchId("OP1"), "OUT", "DAMAGED", 3), ram);
        assertThat(draft.statusCode()).as(draft.body()).isEqualTo(201);
        long id = id(draft);
        var submitted = send("POST", shop, "/" + id + "/submit", version(draft), ram);
        assertThat((String) JsonPath.read(submitted.body(), "$.docNo")).startsWith("ADJ-");

        var self = send("POST", shop, "/" + id + "/post", version(submitted), ram);
        assertThat(self.statusCode()).isEqualTo(403);
        assertThat(self.body()).contains("SECOND_PERSON_REQUIRED");
        assertThat(onHand("OP1")).isEqualTo(10);

        var approved = send("POST", shop, "/" + id + "/post", version(submitted), sita);
        assertThat(approved.statusCode()).as(approved.body()).isEqualTo(200);
        assertThat(onHand("OP1")).isEqualTo(7);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM dbo.stock_ledger
                WHERE doc_type = 'ADJUSTMENT' AND doc_id = ? AND movement_type = 'ADJUSTMENT_OUT'""", Integer.class, id))
                .isEqualTo(1);
    }

    @Test
    void aPostingThatWouldGoNegativeChangesNothing() throws Exception {
        postOpening("OP1", 2);
        var draft = send("POST", shop, "", adjustment(batchId("OP1"), "OUT", "LOST", 5), ram);
        var submitted = send("POST", shop, "/" + id(draft) + "/submit", version(draft), ram);

        var posted = send("POST", shop, "/" + id(draft) + "/post", version(submitted), sita);
        assertThat(posted.statusCode()).as(posted.body()).isEqualTo(409);
        assertThat(posted.body()).contains("INSUFFICIENT_STOCK");
        assertThat((String) JsonPath.read(send("GET", shop, "/" + id(draft), null, ram).body(), "$.status"))
                .isEqualTo("SUBMITTED");
        assertThat(onHand("OP1")).isEqualTo(2);
    }

    @Test
    void rejectNeedsASecondPersonAndAReason_andCancelEndsADraft() throws Exception {
        postOpening("OP1", 10);
        var draft = send("POST", shop, "", adjustment(batchId("OP1"), "IN", "FOUND", 1), ram);
        var submitted = send("POST", shop, "/" + id(draft) + "/submit", version(draft), ram);
        String path = "/" + id(draft) + "/reject";
        int v = JsonPath.read(submitted.body(), "$.version");

        assertThat(send("POST", shop, path, "{\"version\":%d,\"reason\":\"no\"}".formatted(v), ram).statusCode()).isEqualTo(403);
        assertThat(send("POST", shop, path, "{\"version\":%d,\"reason\":\" \"}".formatted(v), sita).statusCode()).isEqualTo(422);
        var rejected = send("POST", shop, path, "{\"version\":%d,\"reason\":\"Count was right\"}".formatted(v), sita);
        assertThat((String) JsonPath.read(rejected.body(), "$.status")).isEqualTo("REJECTED");
        assertThat(send("POST", shop, "/" + id(draft) + "/post", version(rejected), sita).statusCode()).isEqualTo(409);

        var other = send("POST", shop, "", opening("OP9", 1), ram);
        var cancelled = send("POST", shop, "/" + id(other) + "/cancel", version(other), ram);
        assertThat((String) JsonPath.read(cancelled.body(), "$.status")).isEqualTo("CANCELLED");
    }

    @Test
    void documentsAreReachedOnlyThroughTheirOwnLocation_andReadersCannotChangeThem() throws Exception {
        long id = postOpening("OP1", 1);

        assertThat(send("GET", otherShop, "/" + id, null, ram).statusCode()).isEqualTo(404);
        assertThat(send("POST", shop, "", opening("OP2", 1), viewer).statusCode()).isEqualTo(403);
        var list = send("GET", shop, "?status=POSTED", null, viewer);
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(list.body(), "$.total")).isEqualTo(1);
    }

    @Test
    void draftsAreEditable_staleVersionsAre409_andLineErrorsSayWhichLine() throws Exception {
        var draft = send("POST", shop, "", opening("OP1", 1), ram);
        var edited = send("PUT", shop, "/" + id(draft), "{\"version\":0," + opening("OP1", 7).substring(1), ram);
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat(((Number) JsonPath.read(edited.body(), "$.lines[0].qty")).intValue()).isEqualTo(7);
        assertThat(send("PUT", shop, "/" + id(draft), "{\"version\":0," + opening("OP1", 8).substring(1), ram)
                .statusCode()).isEqualTo(409);

        var bad = send("POST", shop, "", adjustment(1L, "IN", "DAMAGED", 1), ram);
        assertThat(bad.statusCode()).isEqualTo(422);
        assertThat(bad.body()).contains("REASON_DIRECTION_MISMATCH").contains("\"line\":1");
    }

    // ---- helpers ----

    private long postOpening(String batchNo, int qty) throws Exception {
        var created = send("POST", shop, "", opening(batchNo, qty), ram);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var posted = send("POST", shop, "/" + id(created) + "/post", version(created), ram);
        assertThat(posted.statusCode()).as(posted.body()).isEqualTo(200);
        return id(created);
    }

    private String opening(String batchNo, int qty) {
        return """
                {"type":"OPENING","lines":[{"productId":%d,"batchNo":"%s","expiryDate":"%s","direction":"IN","qty":%d}]}"""
                .formatted(product, batchNo, EXPIRY, qty);
    }

    private String adjustment(long batchId, String direction, String reason, int qty) {
        return """
                {"type":"ADJUSTMENT","lines":[{"productId":%d,"batchId":%d,"direction":"%s","qty":%d,"reason":"%s"}]}"""
                .formatted(product, batchId, direction, qty, reason);
    }

    private static long id(HttpResponse<String> r) {
        return ((Number) JsonPath.read(r.body(), "$.id")).longValue();
    }

    private static String version(HttpResponse<String> r) {
        return "{\"version\":%d}".formatted(((Number) JsonPath.read(r.body(), "$.version")).intValue());
    }

    private HttpResponse<String> send(String method, long location, String path, String body, String session)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create(
                        "http://localhost:" + port + "/api/v1/inventory/locations/" + location + "/documents" + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(withSession(request, session).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String session(String name, Map<String, Set<AccessScope>> permissions) {
        return createSession(new PharmaUserPrincipal(0L, unique(name), name, null, true, false, false, permissions),
                Map.of());
    }

    private void series(long company, String type, String pattern) {
        jdbc.update("""
                INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width,
                                            created_at, created_by, updated_at, updated_by)
                VALUES (?, NULL, ?, ?, 4, %s)""".formatted(AUDIT), company, type, pattern);
    }

    private long batchId(String batchNo) {
        return jdbc.queryForObject("SELECT id FROM dbo.batch WHERE product_id = ? AND batch_no = ?", Long.class,
                product, batchNo);
    }

    private int onHand(String batchNo) {
        BigDecimal qty = jdbc.queryForObject("""
                SELECT sb.qty_on_hand FROM dbo.stock_balance sb JOIN dbo.batch b ON b.id = sb.batch_id
                WHERE sb.location_id = ? AND b.product_id = ? AND b.batch_no = ?""", BigDecimal.class,
                shop, product, batchNo);
        return qty.intValue();
    }

    private long product() {
        String code = "DOC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', 0, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Docol " + code);
        return jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
    }
}