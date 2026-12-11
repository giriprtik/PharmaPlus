package np.pharmaplus.procurement.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockCommands.Transfer;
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
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/** ADR-024 R9–R11 over HTTP: draft → post by someone else, caps, quarantine/expired, all-or-nothing posting. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@SuppressWarnings("unchecked")
class SupplierReturnHttpIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final String TODAY = LocalDate.now(ZoneId.of("Asia/Kathmandu")).toString();

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired StockService stock;

    private long store;
    private long quarantine;
    private long supplier;
    private long product;
    private long box;                 // 100 tablets
    private String drafter;
    private String poster;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long branch = org.createBranch(company);
        store = org.createLocation(company, branch, "WAREHOUSE", false);
        quarantine = org.createLocation(company, branch, "QUARANTINE", false);
        series(company, "PURCHASE_RECEIPT", "GRN-{FY_SHORT}-{SEQ}");
        series(company, "PURCHASE_RETURN", "PR-{FY_SHORT}-{SEQ}");
        supplier = supplier();
        product = product();
        box = pack(product, "Box", 100);
        Set<AccessScope> mine = Set.of(AccessScope.branch(branch));
        Map<String, Set<AccessScope>> rights = Map.of("procurement.read", mine, "procurement.receive", mine, "procurement.return", mine);
        drafter = session("drafter", rights);
        poster = session("poster", rights);
    }

    @Test
    void anotherPersonPosts_stockLeavesThatBatch_andTheReturnIsNumbered() throws Exception {
        long receipt = receive("2");                                         // 2 boxes = 200 tablets at 2.00 each
        var before = send("GET", "/receipts/" + receipt + "/returnable", null, drafter);
        assertThat(before.statusCode()).isEqualTo(200);
        long line = ((Number) JsonPath.read(before.body(), "$.lines[0].goodsReceiptLineId")).longValue();
        assertThat(num(before, "$.lines[0].returnableQty")).isEqualByComparingTo("2");

        var draft = send("POST", "/supplier-returns", draft(receipt, line, "1", store), drafter);
        assertThat(draft.statusCode()).as(draft.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(draft.body(), "$.status")).isEqualTo("DRAFT");
        assertThat(num(draft, "$.lines[0].amount")).isEqualByComparingTo("200.00");

        var own = send("POST", "/supplier-returns/" + id(draft) + "/post", version(draft), drafter);
        assertThat(own.statusCode()).isEqualTo(422);
        assertThat((List<String>) JsonPath.read(own.body(), "$.violations")).contains("POSTER_IS_DRAFTER");

        var posted = send("POST", "/supplier-returns/" + id(draft) + "/post", version(draft), poster);
        assertThat(posted.statusCode()).as(posted.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(posted.body(), "$.status")).isEqualTo("POSTED");
        assertThat((String) JsonPath.read(posted.body(), "$.docNo")).startsWith("PR-");
        assertThat(onHand(store)).isEqualByComparingTo("100");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dbo.stock_ledger WHERE movement_type = 'SUPPLIER_RETURN' AND doc_id = ?",
                Integer.class, id(draft))).isEqualTo(1);

        var after = send("GET", "/receipts/" + receipt + "/returnable", null, drafter);
        assertThat(num(after, "$.lines[0].returnedQty")).isEqualByComparingTo("1");
        assertThat(num(after, "$.lines[0].returnableQty")).isEqualByComparingTo("1");
    }

    @Test
    void noOneReturnsMoreThanWasReceived() throws Exception {
        long receipt = receive("2");
        long line = receiptLine(receipt);

        var tooMany = send("POST", "/supplier-returns", draft(receipt, line, "3", store), drafter);
        assertThat(tooMany.statusCode()).isEqualTo(422);
        assertThat((List<String>) JsonPath.read(tooMany.body(), "$.violations")).contains("QTY_EXCEEDS_RETURNABLE");
        assertThat(num(tooMany, "$.shortages[0].available")).isEqualByComparingTo("2");

        var all = send("POST", "/supplier-returns", draft(receipt, line, "2", store), drafter);
        send("POST", "/supplier-returns/" + id(all) + "/post", version(all), poster);
        var more = send("POST", "/supplier-returns", draft(receipt, line, "1", store), drafter);
        assertThat(more.statusCode()).isEqualTo(422);
    }

    @Test
    void expiredStockInQuarantineGoesBackToTheSupplier() throws Exception {
        long receipt = receive("1");
        long line = receiptLine(receipt);
        long batch = batchOf(receipt);
        stock.transfer(new Transfer(store, quarantine, batch, Qty.of("50"), DocRef.of("TEST"), "damaged"));
        jdbc.update("UPDATE dbo.batch SET expiry_date = ? WHERE id = ?", LocalDate.parse(TODAY).minusDays(1), batch);

        var draft = send("POST", "/supplier-returns", draft(receipt, line, "0.5", quarantine), drafter);
        assertThat(draft.statusCode()).as(draft.body()).isEqualTo(201);
        var posted = send("POST", "/supplier-returns/" + id(draft) + "/post", version(draft), poster);
        assertThat(posted.statusCode()).as(posted.body()).isEqualTo(200);
        assertThat(onHand(quarantine)).isEqualByComparingTo("0");
        assertThat(onHand(store)).isEqualByComparingTo("50");
    }

    @Test
    void notEnoughOnHandRefusesThePostAndChangesNothing() throws Exception {
        long receipt = receive("2");
        long line = receiptLine(receipt);
        stock.issue(new Issue(store, batchOf(receipt), Qty.of("150"), MovementType.ADJUSTMENT_OUT, DocRef.of("TEST"), "write-off"));

        var draft = send("POST", "/supplier-returns", draft(receipt, line, "1", store), drafter);      // receipt allows 2, shelf has 50
        assertThat(draft.statusCode()).isEqualTo(201);
        var post = send("POST", "/supplier-returns/" + id(draft) + "/post", version(draft), poster);
        assertThat(post.statusCode()).isEqualTo(409);      // inventory answers INSUFFICIENT_STOCK as a conflict
        assertThat((String) JsonPath.read(post.body(), "$.code")).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(jdbc.queryForObject("SELECT status FROM dbo.supplier_return WHERE id = ?", String.class, id(draft))).isEqualTo("DRAFT");
        assertThat(onHand(store)).isEqualByComparingTo("50");
    }

    // ---- helpers ----

    private long receive(String boxes) throws Exception {
        String body = """
                {"supplierId":%d,"purchaseOrderId":null,"supplierInvoiceNo":"%s","supplierInvoiceDate":"%s","lines":[
                 {"purchaseOrderLineId":null,"productId":%d,"packUnitId":%d,"batchNo":"%s","expiryDate":"2030-12-31",
                  "mrp":300,"qty":%s,"freeQty":0,"rate":200}]}"""
                .formatted(supplier, "INV-" + UUID.randomUUID().toString().substring(0, 8), TODAY, product, box,
                        "SR" + ThreadLocalRandom.current().nextInt(100_000), boxes);
        var draft = send("POST", "/receipts", body, drafter);
        assertThat(draft.statusCode()).as(draft.body()).isEqualTo(201);
        var posted = send("POST", "/receipts/" + id(draft) + "/post", version(draft), drafter);
        assertThat(posted.statusCode()).as(posted.body()).isEqualTo(200);
        return id(posted);
    }

    private static String draft(long receipt, long line, String qty, long from) {
        return """
                {"goodsReceiptId":%d,"reason":"Expired / damaged","lines":[{"goodsReceiptLineId":%d,"qty":%s,"fromLocationId":%d}]}"""
                .formatted(receipt, line, qty, from);
    }

    private long receiptLine(long receipt) {
        return jdbc.queryForObject("SELECT id FROM dbo.goods_receipt_line WHERE goods_receipt_id = ? AND line_no = 1", Long.class, receipt);
    }

    private long batchOf(long receipt) {
        return jdbc.queryForObject("SELECT batch_id FROM dbo.goods_receipt_line WHERE goods_receipt_id = ? AND line_no = 1", Long.class, receipt);
    }

    private BigDecimal onHand(long locationId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(sb.qty_on_hand), 0) FROM dbo.stock_balance sb JOIN dbo.batch b ON b.id = sb.batch_id
                WHERE sb.location_id = ? AND b.product_id = ?""", BigDecimal.class, locationId, product);
    }

    private HttpResponse<String> send(String method, String path, String body, String session) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/procurement/locations/" + store + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body));
        return http.send(withSession(request, session).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static long id(HttpResponse<String> r) {
        return ((Number) JsonPath.read(r.body(), "$.id")).longValue();
    }

    private static String version(HttpResponse<String> r) {
        return "{\"version\":%d}".formatted(((Number) JsonPath.read(r.body(), "$.version")).longValue());
    }

    private static BigDecimal num(HttpResponse<String> r, String path) {
        return new BigDecimal(String.valueOf((Object) JsonPath.read(r.body(), path)));
    }

    private String session(String name, Map<String, Set<AccessScope>> permissions) {
        return createSession(new PharmaUserPrincipal(0L, unique(name), name, null, true, false, false, permissions), Map.of());
    }

    private void series(long company, String type, String pattern) {
        jdbc.update("""
                INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                VALUES (?, NULL, ?, ?, 4, %s)""".formatted(AUDIT), company, type, pattern);
    }

    private long supplier() {
        String code = "SRS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String pan = "%09d".formatted(ThreadLocalRandom.current().nextInt(100_000_000, 1_000_000_000));
        jdbc.update("""
                INSERT INTO dbo.supplier (code, name, pan_vat_no, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, %s)""".formatted(AUDIT), code, "Supplier " + code, pan);
        return jdbc.queryForObject("SELECT id FROM dbo.supplier WHERE code = ?", Long.class, code);
    }

    private long product() {
        String code = "SRP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', 0, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Returnable " + code);
        long id = jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
        jdbc.update("""
                INSERT INTO dbo.pack_unit (product_id, name, base_qty, is_base, sellable, purchasable, is_default_sale,
                                           is_default_purchase, is_active, created_at, created_by, updated_at, updated_by)
                VALUES (?, 'Tablet', 1, 1, 1, 0, 1, 0, 1, %s)""".formatted(AUDIT), id);
        return id;
    }

    private long pack(long productId, String name, int size) {
        jdbc.update("""
                INSERT INTO dbo.pack_unit (product_id, name, base_qty, is_base, sellable, purchasable, is_default_sale,
                                           is_default_purchase, is_active, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, 0, 0, 1, 0, 1, 1, %s)""".formatted(AUDIT), productId, name, size);
        return jdbc.queryForObject("SELECT id FROM dbo.pack_unit WHERE product_id = ? AND name = ?", Long.class, productId, name);
    }
}