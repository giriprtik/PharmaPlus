package np.pharmaplus.sales.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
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
import org.springframework.jdbc.core.JdbcTemplate;
import np.pharmaplus.identity.internal.IdentityTestUsers;
import org.springframework.context.ApplicationContext;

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

/** ADR-023 over HTTP: status codes, idempotent replay, error body, per-location access, the day list. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SalesHttpIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kathmandu"));
    private static final AtomicLong USER_IDS = new AtomicLong(900_000);

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired StockService stock;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApplicationContext context;
    private long branch;

    private long shop;
    private long otherShop;
    private long product;
    private long tablet;
    private String cashier;        // sell + read at shop
    private String otherCashier;   // sell + read at otherShop only
    private String reader;         // read at shop only

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        branch = org.createBranch(company);
        shop = org.createLocation(company, branch, "RETAIL_STORE", true);
        otherShop = org.createLocation(company, branch, "RETAIL_STORE", true);
        jdbc.update("""
                INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                VALUES (?, NULL, 'SALES_INVOICE', 'SI-{FY_SHORT}-{SEQ}', 5, %s)""".formatted(AUDIT), company);
        product = product();
        tablet = jdbc.queryForObject("SELECT id FROM dbo.pack_unit WHERE product_id = ? AND is_base = 1", Long.class, product);
        stock.receive(new Receive(shop, product, "H1", null, TODAY.plusYears(1), Qty.of("50"), MovementType.RECEIPT,
                DocRef.of("TEST"), null), new Valuation(new BigDecimal("2.0000"), new BigDecimal("3.0000")));

        cashier = session("cashier", Map.of("sales.sell", Set.of(AccessScope.location(shop)),
                "sales.read", Set.of(AccessScope.location(shop))));
        otherCashier = session("other", Map.of("sales.sell", Set.of(AccessScope.location(otherShop)),
                "sales.read", Set.of(AccessScope.location(otherShop))));
        reader = session("reader", Map.of("sales.read", Set.of(AccessScope.location(shop))));
    }

    @Test
    void aSaleIsIssuedOnce_201ThenReplay200_andReadableOnlyWhereItWasMade() throws Exception {
        var quote = post(cashier, sales(shop) + "/quote", sale(UUID.randomUUID().toString(), "4", "12", null));
        assertThat(quote.statusCode()).isEqualTo(200);
        assertThat(number(quote, "$.totals.total")).isEqualTo(12.0);

        String ref = UUID.randomUUID().toString();
        var first = post(cashier, sales(shop) + "/invoices", sale(ref, "4", "12", null));
        assertThat(first.statusCode()).isEqualTo(201);
        assertThat(first.headers().firstValue("Location")).hasValue(sales(shop) + "/invoices/" + id(first));

        var replay = post(cashier, sales(shop) + "/invoices", sale(ref, "4", "12", null));
        assertThat(replay.statusCode()).isEqualTo(200);
        assertThat(id(replay)).isEqualTo(id(first));
        assertThat(onHand()).isEqualByComparingTo("46");                                 // sold once

        var read = get(cashier, sales(shop) + "/invoices/" + id(first));
        assertThat(read.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(read.body(), "$.docNo")).startsWith("SI-");
        assertThat(read.body()).doesNotContain("unitCost").doesNotContain("costAmount"); // margins stay hidden

        assertThat(get(otherCashier, sales(otherShop) + "/invoices/" + id(first)).statusCode()).isEqualTo(404);
    }

    @Test
    void aRefusedSaleAnswers422WithViolationsLinesAndShortages() throws Exception {
        var r = post(cashier, sales(shop) + "/invoices", sale(UUID.randomUUID().toString(), "60", "1000", null));

        assertThat(r.statusCode()).isEqualTo(422);
        assertThat((String) JsonPath.read(r.body(), "$.code")).isEqualTo("SALES_RULES_VIOLATED");
        assertThat((List<String>) JsonPath.read(r.body(), "$.violations")).contains("INSUFFICIENT_STOCK");
        assertThat((Integer) JsonPath.read(r.body(), "$.lines[0].line")).isEqualTo(1);
        assertThat(number(r, "$.shortages[0].available")).isEqualTo(50.0);
        assertThat(onHand()).isEqualByComparingTo("50");
    }

    @Test
    void accessIsPerLocation_andReadDoesNotSell() throws Exception {
        String body = sale(UUID.randomUUID().toString(), "1", "3", null);
        assertThat(post(otherCashier, sales(shop) + "/quote", body).statusCode()).isEqualTo(403);
        assertThat(post(otherCashier, sales(shop) + "/invoices", body).statusCode()).isEqualTo(403);
        assertThat(get(otherCashier, sales(shop) + "/invoices").statusCode()).isEqualTo(403);

        assertThat(get(reader, sales(shop) + "/invoices").statusCode()).isEqualTo(200);
        assertThat(post(reader, sales(shop) + "/quote", body).statusCode()).isEqualTo(403);
        assertThat(post(reader, sales(shop) + "/invoices", body).statusCode()).isEqualTo(403);

        assertThat(get(cashier, "/api/v1/sales/anything").statusCode()).isEqualTo(403);          // closed by default
        assertThat(get(cashier, "/api/v1/sales/locations/abc/invoices").statusCode()).isEqualTo(400);
        assertThat(onHand()).isEqualByComparingTo("50");
    }

    @Test
    void theDayListFiltersByDateAndSearch_andTotalsTheDay() throws Exception {
        post(cashier, sales(shop) + "/invoices", sale(UUID.randomUUID().toString(), "2", "6", "Ram Thapa"));
        post(cashier, sales(shop) + "/invoices", sale(UUID.randomUUID().toString(), "3", "9", "Sita Rai"));

        var day = get(reader, sales(shop) + "/invoices?date=" + TODAY);
        assertThat(day.statusCode()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(day.body(), "$.total")).isEqualTo(2);
        assertThat(number(day, "$.dayTotal")).isEqualTo(15.0);
        assertThat((List<String>) JsonPath.read(day.body(), "$.items[0].paymentMethods")).containsExactly("CASH");
        assertThat((String) JsonPath.read(day.body(), "$.items[0].customerName")).isEqualTo("Sita Rai");   // newest first

        var sita = get(reader, sales(shop) + "/invoices?q=sita");
        assertThat((Integer) JsonPath.read(sita.body(), "$.total")).isEqualTo(1);

        var wild = get(reader, sales(shop) + "/invoices?q=%25");                          // a literal %, not "everything"
        assertThat((Integer) JsonPath.read(wild.body(), "$.total")).isZero();

        var yesterday = get(reader, sales(shop) + "/invoices?date=" + TODAY.minusDays(1));
        assertThat((Integer) JsonPath.read(yesterday.body(), "$.total")).isZero();
    }
    
    /** F88: a 10% discount (limit 5%) needs a real supervisor's approval; the token is single-use and bound to the cart. */
    @Test
    void aSupervisorApprovedDiscountGoesThrough_onceAndOnlyForItsCart() throws Exception {
        var users = new IdentityTestUsers(context);
        var cashierUser = users.create("cash", "CASHIER", AccessScope.location(shop));
        var supervisor = users.create("sup", "BRANCH_MANAGER", AccessScope.branch(branch));
        String till = createSession(new PharmaUserPrincipal(cashierUser.id(), cashierUser.username(), "Cashier", null,
                true, false, false, Map.of("sales.sell", Set.of(AccessScope.location(shop)),
                        "sales.read", Set.of(AccessScope.location(shop)),
                        "organization.read", Set.of(AccessScope.location(shop)))), Map.of());

        String ref = UUID.randomUUID().toString();
        var refused = post(till, sales(shop) + "/invoices", discounted(ref, null));
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat((String) JsonPath.read(refused.body(), "$.code")).isEqualTo("OVERRIDE_REQUIRED");
        assertThat((String) JsonPath.read(refused.body(), "$.action")).isEqualTo("DISCOUNT_ABOVE_LIMIT");

        var approval = post(till, "/api/v1/overrides", """
                {"action":"DISCOUNT_ABOVE_LIMIT","targetRef":"SALE:%s","locationId":%d,"reason":"regular customer",
                    "supervisorUsername":"%s","supervisorPassword":"%s"}"""
                .formatted(ref, shop, supervisor.username(), IdentityTestUsers.PASSWORD));
        assertThat(approval.statusCode()).isEqualTo(201);
        String token = JsonPath.read(approval.body(), "$.approvalToken");

        var sold = post(till, sales(shop) + "/invoices", discounted(ref, token));
        assertThat(sold.statusCode()).isEqualTo(201);
        assertThat((String) JsonPath.read(sold.body(), "$.overridesUsed")).isEqualTo("DISCOUNT_ABOVE_LIMIT");
        assertThat(number(sold, "$.totals.total")).isEqualTo(5.40);                     // 2 × 3.00 − 10%
        assertThat(number(sold, "$.change")).isEqualTo(0.60);

        var replay = post(till, sales(shop) + "/invoices", discounted(ref, token));      // same cart: no second consume
        assertThat(replay.statusCode()).isEqualTo(200);
        assertThat(id(replay)).isEqualTo(id(sold));

        var otherCart = post(till, sales(shop) + "/invoices", discounted(UUID.randomUUID().toString(), token));
        assertThat(otherCart.statusCode()).isEqualTo(403);                               // used, and bound to SALE:<ref>
        assertThat(onHand()).isEqualByComparingTo("48");
    }

    @Test
    void printsAreCounted_theFirstIsTheOriginal_andTheInvoiceCarriesSellerBsDateAndWords() throws Exception {
        var sold = post(cashier, sales(shop) + "/invoices", sale(UUID.randomUUID().toString(), "4", "12", null));
        String print = sales(shop) + "/invoices/" + id(sold) + "/print";

        var first = post(cashier, print, "");
        assertThat(first.statusCode()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(first.body(), "$.copyNo")).isEqualTo(1);
        assertThat((Boolean) JsonPath.read(first.body(), "$.original")).isTrue();
        assertThat((String) JsonPath.read(first.body(), "$.invoice.seller.panVatNo")).matches("\\d{9}");
        assertThat((String) JsonPath.read(first.body(), "$.invoice.invoiceDateBs")).matches("\\d{4}-\\d{2}-\\d{2}");
        assertThat((String) JsonPath.read(first.body(), "$.invoice.amountInWords")).isEqualTo("Rupees Twelve Only");

        var again = post(reader, print, "");                                              // read is enough to reprint
        assertThat((Integer) JsonPath.read(again.body(), "$.copyNo")).isEqualTo(2);
        assertThat((Boolean) JsonPath.read(again.body(), "$.original")).isFalse();

        assertThat(post(otherCashier, print, "").statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dbo.sales_invoice_print WHERE sales_invoice_id = ?",
                Integer.class, id(sold))).isEqualTo(2);
    }

    // ---- helpers ----

    private String sale(String ref, String qty, String cash, String customer) {
        return """
                {"clientRef":"%s","lines":[{"productId":%d,"packUnitId":%d,"qty":%s}],"customerName":%s,
                 "payments":[{"method":"CASH","amount":%s}]}"""
                .formatted(ref, product, tablet, qty, customer == null ? "null" : "\"" + customer + "\"", cash);
    }

    private String discounted(String ref, String token) {
        return """
                {"clientRef":"%s","lines":[{"productId":%d,"packUnitId":%d,"qty":2,"discountPercent":10}],
                 "payments":[{"method":"CASH","amount":6}],"discountOverrideToken":%s}"""
                .formatted(ref, product, tablet, token == null ? "null" : "\"" + token + "\"");
    }

    private static String sales(long locationId) {
        return "/api/v1/sales/locations/" + locationId;
    }

    private String session(String name, Map<String, Set<AccessScope>> permissions) {
        String username = name + "." + USER_IDS.incrementAndGet();
        return createSession(new PharmaUserPrincipal(USER_IDS.get(), username, name, null, true, false, false, permissions),
                Map.of());
    }

    private HttpResponse<String> post(String session, String path, String json) throws Exception {
        return http.send(withSession(HttpRequest.newBuilder(uri(path)), session)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String session, String path) throws Exception {
        return http.send(withSession(HttpRequest.newBuilder(uri(path)), session).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static long id(HttpResponse<String> r) {
        return ((Number) JsonPath.read(r.body(), "$.id")).longValue();
    }

    private static double number(HttpResponse<String> r, String path) {
        return ((Number) JsonPath.read(r.body(), path)).doubleValue();
    }

    private BigDecimal onHand() {
        return jdbc.queryForObject("SELECT COALESCE(SUM(sb.qty_on_hand), 0) FROM dbo.stock_balance sb "
                + "JOIN dbo.batch b ON b.id = sb.batch_id WHERE b.product_id = ?", BigDecimal.class, product);
    }

    private long product() {
        String code = "SH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', 0, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Httpol " + code);
        long id = jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
        jdbc.update("""
                INSERT INTO dbo.pack_unit (product_id, name, base_qty, is_base, sellable, purchasable, is_default_sale,
                                           is_default_purchase, is_active, created_at, created_by, updated_at, updated_by)
                VALUES (?, 'Tablet', 1, 1, 1, 0, 1, 0, 1, %s)""".formatted(AUDIT), id);
        return id;
    }
}