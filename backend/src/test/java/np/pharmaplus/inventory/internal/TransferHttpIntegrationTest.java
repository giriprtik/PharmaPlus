package np.pharmaplus.inventory.internal;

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

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

/** ADR-025 over HTTP: who may act where, between two branches. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@SuppressWarnings("unchecked")
class TransferHttpIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired StockService stock;

    private long store;          // branch A
    private long shopB;          // branch B
    private long product;
    private long batch;
    private String sender;       // transfer + requisition at branch A
    private String receiver;     // transfer + adjust + requisition at branch B
    private String checker;      // adjust at branch B (the second person)
    private String reader;       // read at branch B

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long branchA = org.createBranch(company);
        long branchB = org.createBranch(company);
        store = org.createLocation(company, branchA, "WAREHOUSE", false);
        org.createLocation(company, branchA, "IN_TRANSIT", false);
        shopB = org.createLocation(company, branchB, "RETAIL_STORE", true);
        for (String[] s : new String[][] {{"STOCK_TRANSFER", "TR-{FY_SHORT}-{SEQ}"}, {"STOCK_REQUISITION", "RQ-{FY_SHORT}-{SEQ}"}}) {
            jdbc.update("""
                    INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                    VALUES (?, NULL, ?, ?, 5, %s)""".formatted(AUDIT), company, s[0], s[1]);
        }
        product = product();
        batch = stock.receive(new Receive(store, product, "H1", null, LocalDate.now().plusYears(1), Qty.of("100"), MovementType.RECEIPT,
                DocRef.of("TEST"), null), new Valuation(new BigDecimal("2.0000"), new BigDecimal("3.0000"))).batchId();

        Set<AccessScope> a = Set.of(AccessScope.branch(branchA));
        Set<AccessScope> b = Set.of(AccessScope.branch(branchB));
        sender = session("sender", Map.of("inventory.read", a, "inventory.transfer", a, "inventory.requisition", a));
        receiver = session("receiver", Map.of("inventory.read", b, "inventory.transfer", b, "inventory.adjust", b, "inventory.requisition", b));
        checker = session("checker", Map.of("inventory.read", b, "inventory.adjust", b));
        reader = session("reader", Map.of("inventory.read", b));
    }

    @Test
    void theSenderDispatches_onlyTheDestinationReceives_andAShortfallBecomesADiscrepancy() throws Exception {
        var draft = send("POST", store, "/transfers", """
                {"toLocationId":%d,"note":"weekly","lines":[{"batchId":%d,"qty":40}]}""".formatted(shopB, batch), sender);
        assertThat(draft.statusCode()).as(draft.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(draft.body(), "$.kind")).isEqualTo("BETWEEN_BRANCHES");
        var sent = send("POST", store, "/transfers/" + id(draft) + "/dispatch", "{\"version\":" + version(draft) + "}", sender);
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(200);

        var incoming = send("GET", shopB, "/transfers?direction=IN", null, receiver);
        assertThat((Integer) JsonPath.read(incoming.body(), "$.total")).isEqualTo(1);

        long line = ((Number) JsonPath.read(sent.body(), "$.lines[0].id")).longValue();
        String receipt = """
                {"lines":[{"lineId":%d,"receivedQty":38}],"version":%d}""".formatted(line, ((Number) JsonPath.read(sent.body(), "$.version")).longValue());
        assertThat(send("POST", shopB, "/transfers/" + id(draft) + "/receive", receipt, sender).statusCode()).isEqualTo(403);   // no rights at B
        assertThat(send("POST", shopB, "/transfers/" + id(draft) + "/receive", receipt, reader).statusCode()).isEqualTo(403);   // read only

        var got = send("POST", shopB, "/transfers/" + id(draft) + "/receive", receipt, receiver);
        assertThat(got.statusCode()).as(got.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(got.body(), "$.status")).isEqualTo("RECEIVED");
        assertThat((String) JsonPath.read(got.body(), "$.lines[0].discrepancyKind")).isEqualTo("SHORT");
    }

    @Test
    void aDiscrepancyNeedsTwoPeopleWithAdjustRightsAtTheDestination() throws Exception {
        long discrepancy = shortReceipt();
        long v = version(send("GET", shopB, "/discrepancies/" + discrepancy, null, receiver));

        assertThat(send("POST", shopB, "/discrepancies/" + discrepancy + "/propose",
                "{\"resolution\":\"WRITTEN_OFF\",\"version\":%d}".formatted(v), reader).statusCode()).isEqualTo(403);
        var proposed = send("POST", shopB, "/discrepancies/" + discrepancy + "/propose",
                "{\"resolution\":\"WRITTEN_OFF\",\"note\":\"broken\",\"version\":%d}".formatted(v), receiver);
        assertThat(proposed.statusCode()).as(proposed.body()).isEqualTo(200);

        var self = send("POST", shopB, "/discrepancies/" + discrepancy + "/confirm", "{\"version\":%d}".formatted(version(proposed)), receiver);
        assertThat(self.statusCode()).isEqualTo(422);
        assertThat((List<String>) JsonPath.read(self.body(), "$.violations")).contains("CONFIRMER_IS_PROPOSER");

        var done = send("POST", shopB, "/discrepancies/" + discrepancy + "/confirm", "{\"version\":%d}".formatted(version(proposed)), checker);
        assertThat(done.statusCode()).as(done.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(done.body(), "$.status")).isEqualTo("RESOLVED");
    }

    @Test
    void branchBRequestsAndTheStoreFillsIt_acrossBranches() throws Exception {
        long tablet = jdbc.queryForObject("SELECT id FROM dbo.pack_unit WHERE product_id = ? AND is_base = 1", Long.class, product);
        var asked = send("POST", shopB, "/requisitions", """
                {"supplyingLocationId":%d,"lines":[{"productId":%d,"packUnitId":%d,"qty":25}]}""".formatted(store, product, tablet), receiver);
        assertThat(asked.statusCode()).as(asked.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(asked.body(), "$.docNo")).startsWith("RQ-");

        var toSupply = send("GET", store, "/requisitions?direction=TO_SUPPLY", null, sender);
        assertThat((Integer) JsonPath.read(toSupply.body(), "$.total")).isEqualTo(1);

        assertThat(send("POST", shopB, "/requisitions/" + id(asked) + "/fill", "{\"version\":%d}".formatted(version(asked)), receiver)
                .statusCode()).isEqualTo(404);                                               // B is not the supplier
        var draft = send("POST", store, "/requisitions/" + id(asked) + "/fill", "{\"version\":%d}".formatted(version(asked)), sender);
        assertThat(draft.statusCode()).as(draft.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(draft.body(), "$.status")).isEqualTo("DRAFT");
        assertThat(((Number) JsonPath.read(draft.body(), "$.toLocationId")).longValue()).isEqualTo(shopB);
    }

    @Test
    void peerLocationsListTheCompanysOtherPlaces() throws Exception {
        var peers = send("GET", store, "/peer-locations", null, sender);
        assertThat(peers.statusCode()).isEqualTo(200);
        assertThat((List<Integer>) JsonPath.read(peers.body(), "$[*].id")).contains((int) shopB).doesNotContain((int) store);
    }

    // ---- helpers ----

    private long shortReceipt() throws Exception {
        var draft = send("POST", store, "/transfers", """
                {"toLocationId":%d,"lines":[{"batchId":%d,"qty":10}]}""".formatted(shopB, batch), sender);
        var sent = send("POST", store, "/transfers/" + id(draft) + "/dispatch", "{\"version\":" + version(draft) + "}", sender);
        long line = ((Number) JsonPath.read(sent.body(), "$.lines[0].id")).longValue();
        var got = send("POST", shopB, "/transfers/" + id(draft) + "/receive", """
                {"lines":[{"lineId":%d,"receivedQty":7}],"version":%d}""".formatted(line, version(sent)), receiver);
        return ((Number) JsonPath.read(got.body(), "$.lines[0].discrepancyId")).longValue();
    }

    private HttpResponse<String> send(String method, long locationId, String path, String body, String session) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/inventory/locations/" + locationId + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body));
        return http.send(withSession(request, session).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static long id(HttpResponse<String> r) {
        return ((Number) JsonPath.read(r.body(), "$.id")).longValue();
    }

    private static long version(HttpResponse<String> r) {
        return ((Number) JsonPath.read(r.body(), "$.version")).longValue();
    }


    private String session(String name, Map<String, Set<AccessScope>> permissions) {
        return createSession(new PharmaUserPrincipal(0L, unique(name), name, null, true, false, false, permissions), Map.of());
    }

    private long product() {
        String code = "TH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', 0, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Carriol " + code);
        long id = jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
        jdbc.update("""
                INSERT INTO dbo.pack_unit (product_id, name, base_qty, is_base, sellable, purchasable, is_default_sale,
                                           is_default_purchase, is_active, created_at, created_by, updated_at, updated_by)
                VALUES (?, 'Tablet', 1, 1, 1, 0, 1, 0, 1, %s)""".formatted(AUDIT), id);
        return id;
    }
}