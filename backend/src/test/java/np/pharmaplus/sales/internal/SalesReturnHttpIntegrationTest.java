package np.pharmaplus.sales.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.internal.IdentityTestUsers;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockCommands.Valuation;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.support.OrganizationTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/** ADR-024 over HTTP: returnable, quote, 201/200, access, 422 body, a real RETURN approval. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@SuppressWarnings("unchecked")
class SalesReturnHttpIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kathmandu"));
    private static final AtomicLong USER_IDS = new AtomicLong(950_000);

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired StockService stock;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApplicationContext context;

    private long branch;
    private long shop;
    private long otherShop;
    private String cashier;
    private String reader;
    private String otherCashier;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        branch = org.createBranch(company);
        shop = org.createLocation(company, branch, "RETAIL_STORE", true);
        otherShop = org.createLocation(company, branch, "RETAIL_STORE", true);
        org.createLocation(company, branch, "QUARANTINE", false);
        for (String[] s : new String[][] {{"SALES_INVOICE", "SI-{FY_SHORT}-{SEQ}"}, {"SALES_RETURN", "CN-{FY_SHORT}-{SEQ}"}}) {
            jdbc.update("""
                    INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                    VALUES (?, NULL, ?, ?, 5, %s)""".formatted(AUDIT), company, s[0], s[1]);
        }
        cashier = session("cashier", Map.of("sales.sell", Set.of(AccessScope.location(shop)),
                "sales.read", Set.of(AccessScope.location(shop)), "sales.return", Set.of(AccessScope.location(shop))));
        reader = session("reader", Map.of("sales.read", Set.of(AccessScope.location(shop))));
        otherCashier = session("other", Map.of("sales.return", Set.of(AccessScope.location(otherShop)),
                "sales.read", Set.of(AccessScope.location(otherShop))));
    }

    @Test
    void returnableThenQuoteThenComplete_201ThenReplay200() throws Exception {
        long product = product(false);
        long invoice = sell(cashier, product, "3", null);
        var before = get(cashier, sales(shop) + "/invoices/" + invoice + "/returnable");
        assertThat(before.statusCode()).isEqualTo(200);
        long line = ((Number) JsonPath.read(before.body(), "$.lines[0].invoiceLineId")).longValue();
        assertThat((Boolean) JsonPath.read(before.body(), "$.withinWindow")).isTrue();
        assertThat((Boolean) JsonPath.read(before.body(), "$.quarantineAvailable")).isTrue();
        assertThat(number(before, "$.lines[0].qtyReturnable")).isEqualTo(3.0);

        String ref = UUID.randomUUID().toString();
        var quote = post(cashier, sales(shop) + "/returns/quote", body(ref, invoice, line, "1", null));
        assertThat(quote.statusCode()).isEqualTo(200);
        assertThat(number(quote, "$.totals.total")).isEqualTo(3.0);
        assertThat((String) JsonPath.read(quote.body(), "$.proposedRefunds[0].method")).isEqualTo("CASH");

        var created = post(cashier, sales(shop) + "/returns", body(ref, invoice, line, "1", null));
        assertThat(created.statusCode()).isEqualTo(201);
        var replay = post(cashier, sales(shop) + "/returns", body(ref, invoice, line, "1", null));
        assertThat(replay.statusCode()).isEqualTo(200);
        assertThat(id(replay)).isEqualTo(id(created));

        var after = get(cashier, sales(shop) + "/invoices/" + invoice + "/returnable");
        assertThat(number(after, "$.lines[0].qtyReturnable")).isEqualTo(2.0);
        assertThat((String) JsonPath.read(after.body(), "$.returns[0].docNo")).startsWith("CN-");
        assertThat(get(reader, sales(shop) + "/returns/" + id(created)).statusCode()).isEqualTo(200);
    }

    @Test
    void returnsAreRefusedWithoutTheRightOrInTheWrongPlace_and422ExplainsWhy() throws Exception {
        long product = product(false);
        long invoice = sell(cashier, product, "2", null);
        long line = lineOf(invoice);
        String b = body(UUID.randomUUID().toString(), invoice, line, "1", null);

        assertThat(get(reader, sales(shop) + "/invoices/" + invoice + "/returnable").statusCode()).isEqualTo(403);
        assertThat(post(reader, sales(shop) + "/returns", b).statusCode()).isEqualTo(403);
        assertThat(post(otherCashier, sales(shop) + "/returns", b).statusCode()).isEqualTo(403);
        assertThat(post(otherCashier, sales(otherShop) + "/returns", b).statusCode()).isEqualTo(404);     // not sold there

        var tooMany = post(cashier, sales(shop) + "/returns", body(UUID.randomUUID().toString(), invoice, line, "5", null));
        assertThat(tooMany.statusCode()).isEqualTo(422);
        assertThat((List<String>) JsonPath.read(tooMany.body(), "$.violations")).contains("QTY_EXCEEDS_RETURNABLE");
        assertThat(number(tooMany, "$.shortages[0].available")).isEqualTo(2.0);
    }

    @Test
    void aPrescriptionReturnGoesThroughWithARealSupervisorApproval() throws Exception {
        var users = new IdentityTestUsers(context);
        var till = users.create("cash", "CASHIER", AccessScope.location(shop));
        var supervisor = users.create("sup", "BRANCH_MANAGER", AccessScope.branch(branch));
        String session = createSession(new PharmaUserPrincipal(till.id(), till.username(), "Cashier", null, true, false, false,
                Map.of("sales.sell", Set.of(AccessScope.location(shop)), "sales.read", Set.of(AccessScope.location(shop)),
                        "sales.return", Set.of(AccessScope.location(shop)),
                        "organization.read", Set.of(AccessScope.location(shop)))), Map.of());

        long rx = product(true);
        long invoice = sell(session, rx, "1", "\"prescriberName\":\"Dr. K\",\"prescriberNmcNo\":\"NMC-1\",");
        long line = lineOf(invoice);
        String ref = UUID.randomUUID().toString();

        var quote = post(session, sales(shop) + "/returns/quote", body(ref, invoice, line, "1", null));
        assertThat((Boolean) JsonPath.read(quote.body(), "$.approvalRequired")).isTrue();
        var refused = post(session, sales(shop) + "/returns", body(ref, invoice, line, "1", null));
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat((String) JsonPath.read(refused.body(), "$.action")).isEqualTo("RETURN");

        var approval = post(session, "/api/v1/overrides", """
                {"action":"RETURN","targetRef":"RETURN:%s","locationId":%d,"reason":"sealed strip",
                 "supervisorUsername":"%s","supervisorPassword":"%s"}"""
                .formatted(ref, shop, supervisor.username(), IdentityTestUsers.PASSWORD));
        assertThat(approval.statusCode()).isEqualTo(201);
        String token = JsonPath.read(approval.body(), "$.approvalToken");

        var done = post(session, sales(shop) + "/returns", body(ref, invoice, line, "1", token));
        assertThat(done.statusCode()).isEqualTo(201);
        assertThat((String) JsonPath.read(done.body(), "$.overridesUsed")).isEqualTo("RETURN");
    }

    @Test
    void creditNotePrintsAreCounted_andCarryTheSellerAndWords() throws Exception {
        long product = product(false);
        long invoice = sell(cashier, product, "1", null);
        var cn = post(cashier, sales(shop) + "/returns", body(UUID.randomUUID().toString(), invoice, lineOf(invoice), "1", null));
        String print = sales(shop) + "/returns/" + id(cn) + "/print";

        var first = post(cashier, print, "");
        assertThat((Integer) JsonPath.read(first.body(), "$.copyNo")).isEqualTo(1);
        assertThat((Boolean) JsonPath.read(first.body(), "$.original")).isTrue();
        assertThat((String) JsonPath.read(first.body(), "$.amountInWords")).isEqualTo("Rupees Three Only");
        assertThat((String) JsonPath.read(first.body(), "$.seller.panVatNo")).matches("\\d{9}");
        assertThat((String) JsonPath.read(first.body(), "$.creditNote.invoiceDocNo")).startsWith("SI-");

        var again = post(reader, print, "");
        assertThat((Integer) JsonPath.read(again.body(), "$.copyNo")).isEqualTo(2);
        assertThat(post(otherCashier, print, "").statusCode()).isEqualTo(403);
    }

    // ---- helpers ----

    private String body(String ref, long invoice, long line, String qty, String token) {
        return """
                {"clientRef":"%s","invoiceId":%d,"reason":"Customer returned it",
                 "lines":[{"invoiceLineId":%d,"qty":%s,"destination":"RESTOCK"}],
                 "refunds":[{"method":"CASH","amount":%s}],"overrideToken":%s}"""
                .formatted(ref, invoice, line, qty, new BigDecimal(qty).multiply(new BigDecimal("3")).toPlainString(),
                        token == null ? "null" : "\"" + token + "\"");
    }

    private long sell(String session, long product, String qty, String extra) throws Exception {
        long pack = jdbc.queryForObject("SELECT id FROM dbo.pack_unit WHERE product_id = ? AND is_base = 1", Long.class, product);
        stock.receive(new Receive(shop, product, "H-" + product, null, TODAY.plusYears(1), Qty.of("50"), MovementType.RECEIPT,
                DocRef.of("TEST"), null), new Valuation(new BigDecimal("2.0000"), new BigDecimal("3.0000")));
        var r = post(session, sales(shop) + "/invoices", """
                {"clientRef":"%s","lines":[{"productId":%d,"packUnitId":%d,"qty":%s}],%s
                 "payments":[{"method":"CASH","amount":%s}]}"""
                .formatted(UUID.randomUUID(), product, pack, qty, extra == null ? "" : extra,
                        new BigDecimal(qty).multiply(new BigDecimal("3")).toPlainString()));
        assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
        return id(r);
    }

    private long lineOf(long invoice) {
        return jdbc.queryForObject("SELECT id FROM dbo.sales_invoice_line WHERE sales_invoice_id = ? AND line_no = 1", Long.class, invoice);
    }

    private static String sales(long locationId) {
        return "/api/v1/sales/locations/" + locationId;
    }

    private String session(String name, Map<String, Set<AccessScope>> permissions) {
        long id = USER_IDS.incrementAndGet();
        return createSession(new PharmaUserPrincipal(id, name + "." + id, name, null, true, false, false, permissions), Map.of());
    }

    private HttpResponse<String> post(String session, String path, String json) throws Exception {
        return http.send(withSession(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)), session)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String session, String path) throws Exception {
        return http.send(withSession(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)), session).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static long id(HttpResponse<String> r) {
        return ((Number) JsonPath.read(r.body(), "$.id")).longValue();
    }

    private static double number(HttpResponse<String> r, String path) {
        return ((Number) JsonPath.read(r.body(), path)).doubleValue();
    }

    private long product(boolean rx) {
        String code = "RH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', ?, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Backol " + code, rx);
        long id = jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
        jdbc.update("""
                INSERT INTO dbo.pack_unit (product_id, name, base_qty, is_base, sellable, purchasable, is_default_sale,
                                           is_default_purchase, is_active, created_at, created_by, updated_at, updated_by)
                VALUES (?, 'Tablet', 1, 1, 1, 0, 1, 0, 1, %s)""".formatted(AUDIT), id);
        return id;
    }
}