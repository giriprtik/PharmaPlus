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

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/** Goods receipts over HTTP: stock + cost + MRP, PO progress, invoice uniqueness, all-or-nothing posting, scope. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GoodsReceiptIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final String TODAY = LocalDate.now(ZoneId.of("Asia/Kathmandu")).toString();

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;

    private long store;
    private long supplier;
    private long product;
    private long box;              // 100 tablets
    private String clerk;
    private String reader;
    private String elsewhere;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long branch = org.createBranch(company);
        store = org.createLocation(company, branch, "WAREHOUSE", false);
        long otherBranch = org.createBranch(company);
        series(company, "PURCHASE_RECEIPT", "GRN-{FY_SHORT}-{SEQ}");
        series(company, "PURCHASE_ORDER", "PO-{FY_SHORT}-{SEQ}");
        supplier = supplier();
        product = product();
        box = pack(product, "Box", 100);
        Set<AccessScope> mine = Set.of(AccessScope.branch(branch));
        clerk = session(Map.of("procurement.read", mine, "procurement.receive", mine, "procurement.order.manage", mine));
        reader = session(Map.of("procurement.read", mine));
        elsewhere = session(Map.of("procurement.read", Set.of(AccessScope.branch(otherBranch)),
                "procurement.receive", Set.of(AccessScope.branch(otherBranch))));
    }

    @Test
    void standaloneReceiptPutsStockInWithCostAndMrp() throws Exception {
        var draft = receipts("POST", "", grn(null, invoice(), line(null, "B1", "300", "10", "1", "250")), clerk);
        assertThat(draft.statusCode()).as(draft.body()).isEqualTo(201);
        var posted = receipts("POST", "/" + id(draft) + "/post", version(draft), clerk);

        assertThat(posted.statusCode()).as(posted.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(posted.body(), "$.docNo")).startsWith("GRN-");
        assertThat(num(posted, "$.totals.total")).isEqualByComparingTo("2500");
        long batchId = ((Number) JsonPath.read(posted.body(), "$.lines[0].batchId")).longValue();
        assertThat(onHand(batchId)).isEqualByComparingTo("1100");                          // (10 + 1) × 100
        assertThat(jdbc.queryForObject("SELECT unit_cost FROM dbo.batch WHERE id = ?", BigDecimal.class, batchId))
                .isEqualByComparingTo("2.2727");
        assertThat(jdbc.queryForObject("SELECT mrp FROM dbo.batch WHERE id = ?", BigDecimal.class, batchId))
                .isEqualByComparingTo("3.0000");                                           // 300 per box of 100
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM dbo.stock_ledger WHERE batch_id = ? AND doc_type = 'GOODS_RECEIPT' AND movement_type = 'RECEIPT'""",
                Integer.class, batchId)).isEqualTo(1);
    }

    @Test
    void receivingAgainstAnOrderTracksQuantitiesAndRefusesTooMuch() throws Exception {
        var po = orders("POST", "", "{\"supplierId\":%d,\"lines\":[{\"productId\":%d,\"packUnitId\":%d,\"qty\":10,\"rate\":250}]}"
                .formatted(supplier, product, box), clerk);
        var ordered = orders("POST", "/" + id(po) + "/order", version(po), clerk);
        long poId = id(ordered);
        long poLine = ((Number) JsonPath.read(ordered.body(), "$.lines[0].id")).longValue();

        post(grn(poId, invoice(), line(poLine, "P1", null, "4", null, "250")));
        assertThat(poStatus(poId)).isEqualTo("PARTIAL");

        var tooMuch = receipts("POST", "", grn(poId, invoice(), line(poLine, "P2", null, "7", null, "250")), clerk);
        assertThat(tooMuch.statusCode()).isEqualTo(422);
        assertThat(tooMuch.body()).contains("OVER_RECEIPT").contains("\"line\":1");

        post(grn(poId, invoice(), line(poLine, "P2", null, "6", null, "250")));
        assertThat(poStatus(poId)).isEqualTo("RECEIVED");
        assertThat(jdbc.queryForObject("SELECT received_qty FROM dbo.purchase_order_line WHERE id = ?", BigDecimal.class, poLine))
                .isEqualByComparingTo("10");
    }

    @Test
    void theSameSupplierBillCannotBeEnteredTwice() throws Exception {
        String bill = invoice();
        assertThat(receipts("POST", "", grn(null, bill, line(null, "D1", null, "1", null, "1")), clerk).statusCode()).isEqualTo(201);

        var again = receipts("POST", "", grn(null, " " + bill.toLowerCase(Locale.ROOT) + " ", line(null, "D2", null, "1", null, "1")), clerk);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(again.body()).contains("DUPLICATE_SUPPLIER_INVOICE");
    }

    @Test
    void aFailedPostChangesNothingAndUsesNoNumber() throws Exception {
        var first = post(grn(null, invoice(), line(null, "M1", "300", "1", null, "250")));
        assertThat((String) JsonPath.read(first.body(), "$.docNo")).endsWith("0001");
        long batchId = ((Number) JsonPath.read(first.body(), "$.lines[0].batchId")).longValue();

        var draft = receipts("POST", "", grn(null, invoice(), line(null, "M1", "350", "1", null, "250")), clerk);   // other MRP
        var refused = receipts("POST", "/" + id(draft) + "/post", version(draft), clerk);
        assertThat(refused.statusCode()).isEqualTo(422);
        assertThat(refused.body()).contains("MRP_MISMATCH").contains("\"line\":1");
        assertThat((String) JsonPath.read(receipts("GET", "/" + id(draft), null, clerk).body(), "$.status")).isEqualTo("DRAFT");
        assertThat(onHand(batchId)).isEqualByComparingTo("100");

        var next = post(grn(null, invoice(), line(null, "M2", null, "1", null, "250")));
        assertThat((String) JsonPath.read(next.body(), "$.docNo")).endsWith("0002");        // the failed post used none
    }

    @Test
    void accessFollowsTheReceivingLocation() throws Exception {
        var draft = receipts("POST", "", grn(null, invoice(), line(null, "S1", null, "1", null, "1")), clerk);
        long id = id(draft);

        assertThat(receipts("GET", "/" + id, null, reader).statusCode()).isEqualTo(200);
        assertThat(receipts("POST", "/" + id + "/post", version(draft), reader).statusCode()).isEqualTo(403);
        assertThat(receipts("GET", "/" + id, null, elsewhere).statusCode()).isEqualTo(403);
    }

    @Test
    void twoEditsFromTheSameVersion_theSecondIsRefused() throws Exception {
        String body = grn(null, invoice(), line(null, "F97", "300", "1", "0", "200"));
        var draft = receipts("POST", "", body, clerk);
        long v = ((Number) JsonPath.read(draft.body(), "$.version")).longValue();
        String edit = body.substring(0, body.length() - 1) + ",\"version\":" + v + "}";   // same lines, same header

        assertThat(receipts("PUT", "/" + id(draft), edit, clerk).statusCode()).isEqualTo(200);
        assertThat(receipts("PUT", "/" + id(draft), edit, clerk).statusCode()).isEqualTo(409);   // stale: must not overwrite
    }

    // ---- helpers ----

    private static String line(Long poLine, String batch, String mrp, String qty, String free, String rate) {
        return """
                {"purchaseOrderLineId":%s,"productId":%s,"packUnitId":%s,"batchNo":"%s","expiryDate":"2030-12-31",
                 "mrp":%s,"qty":%s,"freeQty":%s,"rate":%s}"""
                .formatted(poLine, "%d", "%d", batch, mrp, qty, free, rate);
    }

    private String grn(Long poId, String invoice, String line) {
        return """
                {"supplierId":%d,"purchaseOrderId":%s,"supplierInvoiceNo":"%s","supplierInvoiceDate":"%s","lines":[%s]}"""
                .formatted(supplier, poId, invoice, TODAY, line.formatted(product, box));
    }

    private HttpResponse<String> post(String body) throws Exception {
        var draft = receipts("POST", "", body, clerk);
        assertThat(draft.statusCode()).as(draft.body()).isEqualTo(201);
        var posted = receipts("POST", "/" + id(draft) + "/post", version(draft), clerk);
        assertThat(posted.statusCode()).as(posted.body()).isEqualTo(200);
        return posted;
    }

    private static String invoice() {
        return "INV-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private String poStatus(long poId) {
        return jdbc.queryForObject("SELECT status FROM dbo.purchase_order WHERE id = ?", String.class, poId);
    }

    private BigDecimal onHand(long batchId) {
        return jdbc.queryForObject("SELECT SUM(qty_on_hand) FROM dbo.stock_balance WHERE batch_id = ?", BigDecimal.class, batchId);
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

    private HttpResponse<String> receipts(String method, String path, String body, String session) throws Exception {
        return send(method, "/receipts" + path, body, session);
    }

    private HttpResponse<String> orders(String method, String path, String body, String session) throws Exception {
        return send(method, "/orders" + path, body, session);
    }

    private HttpResponse<String> send(String method, String path, String body, String session) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(
                        "http://localhost:" + port + "/api/v1/procurement/locations/" + store + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body));
        return http.send(withSession(request, session).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String session(Map<String, Set<AccessScope>> permissions) {
        return createSession(new PharmaUserPrincipal(0L, unique("grn"), "GRN", null, true, false, false, permissions), Map.of());
    }

    private void series(long company, String type, String pattern) {
        jdbc.update("""
                INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                VALUES (?, NULL, ?, ?, 4, %s)""".formatted(AUDIT), company, type, pattern);
    }

    private long supplier() {
        String code = "SUP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String pan = "%09d".formatted(ThreadLocalRandom.current().nextInt(100_000_000, 1_000_000_000));
        jdbc.update("""
                INSERT INTO dbo.supplier (code, name, pan_vat_no, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, %s)""".formatted(AUDIT), code, "Supplier " + code, pan);
        return jdbc.queryForObject("SELECT id FROM dbo.supplier WHERE code = ?", Long.class, code);
    }

    private long product() {
        String code = "GRN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', 0, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Receivol " + code);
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