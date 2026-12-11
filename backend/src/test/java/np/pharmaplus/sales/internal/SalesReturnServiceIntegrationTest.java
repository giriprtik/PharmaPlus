package np.pharmaplus.sales.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockCommands.Valuation;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.sales.api.ReturnDtos.*;
import np.pharmaplus.sales.api.SaleDtos.*;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.support.OrganizationTestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** ADR-024 R1–R7 through the service. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SalesReturnServiceIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kathmandu"));

    @LocalServerPort int port;
    @Autowired SaleService sales;
    @Autowired SalesReturnService returns;
    @Autowired StockService stock;
    @Autowired JdbcTemplate jdbc;

    private long shop;
    private long quarantine;
    private long product;
    private long tablet;
    private long batch;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long branch = org.createBranch(company);
        shop = org.createLocation(company, branch, "RETAIL_STORE", true);
        quarantine = org.createLocation(company, branch, "QUARANTINE", false);
        for (String[] s : new String[][] {{"SALES_INVOICE", "SI-{FY_SHORT}-{SEQ}"}, {"SALES_RETURN", "CN-{FY_SHORT}-{SEQ}"}}) {
            jdbc.update("""
                    INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                    VALUES (?, NULL, ?, ?, 5, %s)""".formatted(AUDIT), company, s[0], s[1]);
        }
        product = product(false);
        tablet = packOf(product);
        batch = receive(product, "R1", "100");
        signIn(Map.of("sales.sell", Set.of(AccessScope.location(shop)), "sales.return", Set.of(AccessScope.location(shop))));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void partialReturnsAddUpToTheInvoice_stockComesBack_andNoMoreThanWasSold() {
        var inv = sell(product, tablet, "3", "CASH", "9");
        long line = invoiceLine(inv.id());

        var first = returns.complete(shop, ret(inv.id(), line, "1", "RESTOCK", "CASH", "3")).view();
        var rest = returns.complete(shop, ret(inv.id(), line, "2", "RESTOCK", "CASH", "6")).view();

        assertThat(first.docNo()).startsWith("CN-");
        assertThat(first.invoiceDocNo()).isEqualTo(inv.docNo());
        assertThat(first.totals().total().add(rest.totals().total())).isEqualByComparingTo(inv.totals().total());
        assertThat(onHand(shop)).isEqualByComparingTo("100");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dbo.stock_ledger WHERE movement_type = 'CUSTOMER_RETURN' AND doc_id IN (?, ?)",
                Integer.class, first.id(), rest.id())).isEqualTo(2);
        assertThat(codes(() -> returns.complete(shop, ret(inv.id(), line, "1", "RESTOCK", "CASH", "3"))))
                .contains("QTY_EXCEEDS_RETURNABLE");
    }

    @Test
    void aRetryWithTheSameClientRefReturnsTheSameCreditNote() {
        var inv = sell(product, tablet, "2", "CASH", "6");
        var req = ret(inv.id(), invoiceLine(inv.id()), "1", "RESTOCK", "CASH", "3");

        var first = returns.complete(shop, req);
        var again = returns.complete(shop, req);

        assertThat(first.created()).isTrue();
        assertThat(again.created()).isFalse();
        assertThat(again.view().id()).isEqualTo(first.view().id());
        assertThat(onHand(shop)).isEqualByComparingTo("99");                      // 100 − 2 + 1, once
    }

    @Test
    void damagedGoesToQuarantine_andAnExpiredBatchAlwaysDoes() {
        var inv = sell(product, tablet, "2", "CASH", "6");
        long line = invoiceLine(inv.id());

        var damaged = returns.complete(shop, ret(inv.id(), line, "1", "QUARANTINE", "CASH", "3")).view();
        assertThat(damaged.lines().get(0).toLocationId()).isEqualTo(quarantine);

        jdbc.update("UPDATE dbo.batch SET expiry_date = ? WHERE id = ?", TODAY.minusDays(1), batch);
        var expired = returns.complete(shop, ret(inv.id(), line, "1", "RESTOCK", "CASH", "3")).view();
        assertThat(expired.lines().get(0).destination()).isEqualTo("QUARANTINE");
        assertThat(onHandAt(quarantine)).isEqualByComparingTo("2");
        assertThat(onHand(shop)).isEqualByComparingTo("98");
    }

    @Test
    void prescriptionItemsNeedASupervisor_andNothingMovesWithout() {
        long rx = product(true);
        long rxTablet = packOf(rx);
        receive(rx, "RX1", "10");
        var inv = sales.complete(shop, new SaleRequest(UUID.randomUUID().toString(),
                List.of(new SaleLineRequest(rx, rxTablet, BigDecimal.ONE, null)), null, null, null, "Dr. K", "NMC-1", null,
                List.of(new TenderRequest("CASH", new BigDecimal("3"), null)), null, null));

        assertThatThrownBy(() -> returns.complete(shop, ret(inv.id(), invoiceLine(inv.id()), "1", "RESTOCK", "CASH", "3")))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).details()).containsEntry("action", "RETURN"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dbo.sales_return WHERE sales_invoice_id = ?", Integer.class, inv.id()))
                .isZero();
    }

    @Test
    void refundsGoBackInTheTenderThatPaid() {
        var byCard = sell(product, tablet, "3", "CARD", "9");
        long line = invoiceLine(byCard.id());
        assertThat(returns.complete(shop, ret(byCard.id(), line, "1", "RESTOCK", "CARD", "3")).created()).isTrue();
        assertThat(codes(() -> returns.complete(shop, ret(byCard.id(), line, "1", "RESTOCK", "CARD", "7"))))
                .contains("REFUND_MISMATCH");

        var byCash = sell(product, tablet, "1", "CASH", "3");
        assertThat(codes(() -> returns.complete(shop, ret(byCash.id(), invoiceLine(byCash.id()), "1", "RESTOCK", "CARD", "3"))))
                .contains("REFUND_EXCEEDS_TENDER");
    }

    // ---- helpers ----

    private InvoiceView sell(long productId, long pack, String qty, String method, String amount) {
        return sales.complete(shop, new SaleRequest(UUID.randomUUID().toString(),
                List.of(new SaleLineRequest(productId, pack, new BigDecimal(qty), null)), null, null, null, null, null, null,
                List.of(new TenderRequest(method, new BigDecimal(amount), "REF")), null, null));
    }

    private static ReturnRequest ret(long invoiceId, long invoiceLineId, String qty, String destination, String method, String amount) {
        return new ReturnRequest(UUID.randomUUID().toString(), invoiceId, "Customer changed mind",
                List.of(new ReturnLineRequest(invoiceLineId, new BigDecimal(qty), destination)),
                List.of(new RefundRequest(method, new BigDecimal(amount), null)), null);
    }

    private long invoiceLine(long invoiceId) {
        return jdbc.queryForObject("SELECT id FROM dbo.sales_invoice_line WHERE sales_invoice_id = ? AND line_no = 1",
                Long.class, invoiceId);
    }

    @SuppressWarnings("unchecked")
    private static List<String> codes(Runnable action) {
        try {
            action.run();
        } catch (BusinessException e) {
            return (List<String>) e.details().get("violations");
        }
        throw new AssertionError("expected the return to be refused");
    }

    private void signIn(Map<String, Set<AccessScope>> permissions) {
        var principal = new PharmaUserPrincipal(1L, unique("cashier"), "Cashier", null, true, false, false, permissions);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    private BigDecimal onHand(long locationId) {
        return onHandAt(locationId);
    }

    private BigDecimal onHandAt(long locationId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(sb.qty_on_hand), 0) FROM dbo.stock_balance sb JOIN dbo.batch b ON b.id = sb.batch_id
                WHERE sb.location_id = ? AND b.product_id = ?""", BigDecimal.class, locationId, product);
    }

    private long receive(long productId, String batchNo, String tablets) {
        return stock.receive(new Receive(shop, productId, batchNo, null, TODAY.plusYears(1), Qty.of(tablets), MovementType.RECEIPT,
                DocRef.of("TEST"), null), new Valuation(new BigDecimal("2.0000"), new BigDecimal("3.0000"))).batchId();
    }

    private long product(boolean rx) {
        String code = "RET-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', ?, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Returnol " + code, rx);
        long id = jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
        jdbc.update("""
                INSERT INTO dbo.pack_unit (product_id, name, base_qty, is_base, sellable, purchasable, is_default_sale,
                                           is_default_purchase, is_active, created_at, created_by, updated_at, updated_by)
                VALUES (?, 'Tablet', 1, 1, 1, 0, 1, 0, 1, %s)""".formatted(AUDIT), id);
        return id;
    }

    private long packOf(long productId) {
        return jdbc.queryForObject("SELECT id FROM dbo.pack_unit WHERE product_id = ? AND is_base = 1", Long.class, productId);
    }
}