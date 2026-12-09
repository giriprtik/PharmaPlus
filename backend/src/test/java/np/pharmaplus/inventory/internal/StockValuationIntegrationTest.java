package np.pharmaplus.inventory.internal;

import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockCommands.Valuation;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.support.OrganizationTestData;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** ADR-022 P5: batch cost (weighted average), MRP once per batch, cost snapshot on every ledger row. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StockValuationIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final LocalDate EXPIRY = LocalDate.of(2030, 12, 31);

    @LocalServerPort int port;
    @Autowired StockService stock;
    @Autowired JdbcTemplate jdbc;

    private long shop;
    private long store;
    private long product;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long branch = org.createBranch(company);
        shop = org.createLocation(company, branch, "RETAIL_STORE", true);
        store = org.createLocation(company, branch, "WAREHOUSE", false);
        product = product();
    }

    @Test
    void firstCostedReceiptSetsCostAndMrp_andTheLedgerRowKeepsTheCost() {
        var r = receive(shop, "V1", "100", new Valuation(new BigDecimal("2.2727"), new BigDecimal("3.0000")));

        assertThat(cost(r.batchId())).isEqualByComparingTo("2.2727");
        assertThat(mrp(r.batchId())).isEqualByComparingTo("3.0000");
        assertThat(ledgerCosts(r.batchId())).containsExactly(new BigDecimal("2.2727"));
    }

    @Test
    void repeatReceiptAveragesOverStockAtEveryLocation() {
        var first = receive(shop, "V2", "100", new Valuation(new BigDecimal("2.0000"), null));
        receive(store, "V2", "50", new Valuation(new BigDecimal("3.5000"), null));     // other location, same batch

        assertThat(cost(first.batchId())).isEqualByComparingTo("2.5000");                 // (200 + 175) / 150
        assertThat(ledgerCosts(first.batchId())).containsExactly(new BigDecimal("2.0000"), new BigDecimal("3.5000"));
    }

    @Test
    void issuesCarryTheBatchCost() {
        var r = receive(shop, "V3", "10", new Valuation(new BigDecimal("4.1234"), null));
        stock.issue(new Issue(shop, r.batchId(), Qty.of(3), MovementType.ISSUE, DocRef.of("TEST"), "sold"));

        assertThat(jdbc.queryForObject("SELECT unit_cost FROM dbo.stock_ledger WHERE batch_id = ? AND movement_type = 'ISSUE'",
                BigDecimal.class, r.batchId())).isEqualByComparingTo("4.1234");
    }

    @Test
    void uncostedOpeningStockTakesTheFirstReceivedCost() {
        var opening = stock.receive(new Receive(shop, product, "V4", null, EXPIRY, Qty.of(20), MovementType.OPENING,
                DocRef.of("TEST"), null));
        assertThat(cost(opening.batchId())).isNull();

        receive(shop, "V4", "10", new Valuation(new BigDecimal("5.0000"), null));
        assertThat(cost(opening.batchId())).isEqualByComparingTo("5.0000");              // F85: unknown counts as the new cost
    }

    @Test
    void aDifferentMrpForTheSameBatchIsRejectedAndChangesNothing() {
        var r = receive(shop, "V5", "10", new Valuation(new BigDecimal("1.0000"), new BigDecimal("2.0000")));

        assertThatThrownBy(() -> receive(shop, "V5", "10", new Valuation(new BigDecimal("1.0000"), new BigDecimal("2.5000"))))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).details().get("violations"))
                .asInstanceOf(InstanceOfAssertFactories.LIST).contains("MRP_MISMATCH");
        assertThatThrownBy(() -> receive(shop, "V6", "1", new Valuation(new BigDecimal("-1"), null)))
                .isInstanceOf(BusinessException.class);
        assertThat(onHand(r.batchId())).isEqualByComparingTo("10");
    }

    // ---- helpers ----

    private np.pharmaplus.inventory.api.StockCommands.Result receive(long location, String batchNo, String qty, Valuation v) {
        return stock.receive(new Receive(location, product, batchNo, null, EXPIRY, Qty.of(qty), MovementType.RECEIPT,
                DocRef.of("TEST"), null), v);
    }

    private BigDecimal cost(long batchId) {
        return jdbc.queryForObject("SELECT unit_cost FROM dbo.batch WHERE id = ?", BigDecimal.class, batchId);
    }

    private BigDecimal mrp(long batchId) {
        return jdbc.queryForObject("SELECT mrp FROM dbo.batch WHERE id = ?", BigDecimal.class, batchId);
    }

    private java.util.List<BigDecimal> ledgerCosts(long batchId) {
        return jdbc.queryForList("SELECT unit_cost FROM dbo.stock_ledger WHERE batch_id = ? ORDER BY id", BigDecimal.class, batchId);
    }

    private BigDecimal onHand(long batchId) {
        return jdbc.queryForObject("SELECT SUM(qty_on_hand) FROM dbo.stock_balance WHERE batch_id = ?", BigDecimal.class, batchId);
    }

    private long product() {
        String code = "VAL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', 0, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Valuol " + code);
        return jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
    }
}