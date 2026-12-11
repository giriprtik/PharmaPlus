package np.pharmaplus.sales.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockCommands.Valuation;
import np.pharmaplus.inventory.api.StockService;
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

/** ADR-023 through the service: FEFO batch-wise lines, idempotency, overrides, Rx, stock, payment, location. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SaleServiceIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kathmandu"));

    @LocalServerPort int port;
    @Autowired SaleService sales;
    @Autowired StockService stock;
    @Autowired JdbcTemplate jdbc;

    private long shop;
    private long warehouse;
    private long product;
    private long tablet;
    private long strip;
    private long batchSoon;
    private long batchLater;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long branch = org.createBranch(company);
        shop = org.createLocation(company, branch, "RETAIL_STORE", true);
        warehouse = org.createLocation(company, branch, "WAREHOUSE", false);
        jdbc.update("""
                INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                VALUES (?, NULL, 'SALES_INVOICE', 'SI-{FY_SHORT}-{SEQ}', 5, %s)""".formatted(AUDIT), company);
        product = product(false);
        tablet = packOf(product, "Tablet");
        strip = pack(product, "Strip", 10);
        batchSoon = receive(product, "S1", TODAY.plusMonths(2), "7");          // FEFO first: 7 tablets
        batchLater = receive(product, "S2", TODAY.plusYears(2), "100");
        signIn(Map.of("sales.sell", Set.of(AccessScope.location(shop))));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void oneStripAcrossTwoBatchesBecomesTwoLines_andStockMovesPerLine() {
        var invoice = sales.complete(shop, sale(UUID.randomUUID().toString(), line(product, strip, "1", null), cash("50")));

        assertThat(invoice.docNo()).startsWith("SI-");
        assertThat(invoice.lines()).extracting(SaleLineView::batchNo).containsExactly("S1", "S2");
        assertThat(invoice.lines()).extracting(l -> l.qty().stripTrailingZeros().toPlainString()).containsExactly("0.7", "0.3");
        assertThat(invoice.totals().total()).isEqualByComparingTo("30.00");               // 10 tablets × 3.00
        assertThat(invoice.change()).isEqualByComparingTo("20.00");
        assertThat(onHand(batchSoon)).isEqualByComparingTo("0");
        assertThat(onHand(batchLater)).isEqualByComparingTo("97");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM dbo.stock_ledger WHERE doc_type = 'SALES_INVOICE' AND doc_id = ? AND doc_line_id IS NOT NULL""",
                Integer.class, invoice.id())).isEqualTo(2);
    }

    @Test
    void aRetryWithTheSameCartReturnsTheSameInvoiceAndSellsOnce() {
        String ref = UUID.randomUUID().toString();
        var first = sales.complete(shop, sale(ref, line(product, tablet, "4", null), cash("12")));
        var again = sales.complete(shop, sale(ref, line(product, tablet, "4", null), cash("12")));

        assertThat(again.id()).isEqualTo(first.id());
        assertThat(onHand(batchSoon)).isEqualByComparingTo("3");                          // 7 − 4, once
    }

    @Test
    void aDiscountAboveTheLimitNeedsAnOverride_andNothingIsSoldWithout() {
        var cart = sale(UUID.randomUUID().toString(), line(product, tablet, "2", "10"), cash("10"));   // limit is 5%
        assertThat(sales.quote(shop, cart).discountOverrideRequired()).isTrue();

        assertThatThrownBy(() -> sales.complete(shop, cart)).isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).details()).containsEntry("action", "DISCOUNT_ABOVE_LIMIT"));
        assertThat(onHand(batchSoon)).isEqualByComparingTo("7");
    }

    @Test
    void prescriptionOnlyProductsNeedThePrescriber() {
        long rx = product(true);
        long rxTablet = packOf(rx, "Tablet");
        receive(rx, "RX1", TODAY.plusYears(1), "10");
        var noPrescriber = sale(UUID.randomUUID().toString(), line(rx, rxTablet, "1", null), cash("3"));
        assertThat(codes(() -> sales.complete(shop, noPrescriber))).contains("PRESCRIBER_REQUIRED");

        var ok = new SaleRequest(UUID.randomUUID().toString(), List.of(line(rx, rxTablet, "1", null)), null, null, null,
                "Dr. Sharma", "NMC-12345", "Hari", List.of(cash("3")), null, null);
        var invoice = sales.complete(shop, ok);
        assertThat(invoice.prescriberNmcNo()).isEqualTo("NMC-12345");
        assertThat(invoice.lines().get(0).prescriptionRequired()).isTrue();
    }

    @Test
    void notEnoughStock_wrongPlace_shortPayment_areRefusedAndChangeNothing() {
        assertThat(codes(() -> sales.complete(shop, sale(UUID.randomUUID().toString(), line(product, strip, "20", null), cash("1000")))))
                .contains("INSUFFICIENT_STOCK");
        assertThat(codes(() -> sales.complete(warehouse, sale(UUID.randomUUID().toString(), line(product, tablet, "1", null), cash("3")))))
                .contains("LOCATION_NOT_FOR_SALE");
        assertThat(codes(() -> sales.complete(shop, sale(UUID.randomUUID().toString(), line(product, tablet, "4", null), cash("5")))))
                .contains("UNDERPAID");
        assertThat(onHand(batchSoon)).isEqualByComparingTo("7");
        assertThat(onHand(batchLater)).isEqualByComparingTo("100");
    }

    @Test
    void aQuoteShowsTheShortageWithoutTouchingStock() {
        var quote = sales.quote(shop, sale(UUID.randomUUID().toString(), line(product, strip, "11", null), List.of()));
        assertThat(quote.problems()).extracting(Problem::code).contains("INSUFFICIENT_STOCK");
        assertThat(quote.shortages()).extracting(s -> s.available().stripTrailingZeros().toPlainString()).containsExactly("107");
        assertThat(onHand(batchLater)).isEqualByComparingTo("100");
    }

    // ---- helpers ----

    private static SaleLineRequest line(long productId, long pack, String qty, String discount) {
        return new SaleLineRequest(productId, pack, new BigDecimal(qty), discount == null ? null : new BigDecimal(discount));
    }

    private static TenderRequest cash(String amount) {
        return new TenderRequest("CASH", new BigDecimal(amount), null);
    }

    private static SaleRequest sale(String ref, SaleLineRequest line, TenderRequest payment) {
        return sale(ref, line, List.of(payment));
    }

    private static SaleRequest sale(String ref, SaleLineRequest line, List<TenderRequest> payments) {
        return new SaleRequest(ref, List.of(line), null, null, null, null, null, null, payments, null, null);
    }

    @SuppressWarnings("unchecked")
    private static List<String> codes(Runnable action) {
        try {
            action.run();
        } catch (BusinessException e) {
            return (List<String>) e.details().get("violations");
        }
        throw new AssertionError("expected the sale to be refused");
    }

    private void signIn(Map<String, Set<AccessScope>> permissions) {
        var principal = new PharmaUserPrincipal(1L, unique("cashier"), "Cashier", null, true, false, false, permissions);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    private BigDecimal onHand(long batchId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(qty_on_hand), 0) FROM dbo.stock_balance WHERE batch_id = ?",
                BigDecimal.class, batchId);
    }

    private long receive(long productId, String batchNo, LocalDate expiry, String tablets) {
        return stock.receive(new Receive(shop, productId, batchNo, null, expiry, Qty.of(tablets), MovementType.RECEIPT,
                DocRef.of("TEST"), null), new Valuation(new BigDecimal("2.0000"), new BigDecimal("3.0000"))).batchId();
    }

    private long product(boolean rx) {
        String code = "SAL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', ?, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Sellol " + code, rx);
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
                VALUES (?, ?, ?, 0, 1, 1, 0, 1, 1, %s)""".formatted(AUDIT), productId, name, size);
        return packOf(productId, name);
    }

    private long packOf(long productId, String name) {
        return jdbc.queryForObject("SELECT id FROM dbo.pack_unit WHERE product_id = ? AND name = ?", Long.class, productId, name);
    }
}