package np.pharmaplus.inventory.internal;

import np.pharmaplus.inventory.api.ExpiryState;
import np.pharmaplus.inventory.api.FefoAllocator;
import np.pharmaplus.inventory.api.FefoAllocator.Line;
import np.pharmaplus.inventory.api.InventoryErrors;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.support.OrganizationTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;   // ← same import as the other inventory tests
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static np.pharmaplus.inventory.api.MovementType.OPENING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FefoIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kathmandu"));

    @LocalServerPort int port;
    @Autowired StockService stock;
    @Autowired FefoAllocator fefo;
    @Autowired StockBalanceRepository balances;
    @Autowired JdbcTemplate jdbc;

    private long shop;
    private long store;
    private long medicine;
    private long bandage;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long branch = org.createBranch(company);
        shop = org.createLocation(company, branch, "RETAIL_STORE", true);
        store = org.createLocation(company, branch, "MAIN_STORE", false);
        medicine = product("MEDICINE", true);
        bandage = product("MEDICAL_SUPPLY", false);
    }

    @Test
    void earliestExpiryFirst_splitAcrossBatches() {
        long later = receive(shop, medicine, "LATE", TODAY.plusYears(3), "10");
        long sooner = receive(shop, medicine, "SOON", TODAY.plusYears(1), "5");

        List<Line> taken = fefo.issue(shop, medicine, Qty.of(8), DocRef.of("TEST"), null);

        assertThat(taken).extracting(l -> l.batchNo() + "=" + l.qty()).containsExactly("SOON=5", "LATE=3");
        assertThat(onHand(shop, sooner).isZero()).isTrue();
        assertThat(onHand(shop, later)).isEqualTo(Qty.of(7));
    }

    @Test
    void skipsExpiredQuarantinedAndOtherLocations() {
        receive(shop, medicine, "OLD", LocalDate.of(2020, 1, 31), "50");                     // expired
        long quarantined = receive(shop, medicine, "QUA", TODAY.plusYears(1), "50");
        jdbc.update("UPDATE dbo.batch SET status = 'QUARANTINED' WHERE id = ?", quarantined);
        receive(store, medicine, "ELSEWHERE", TODAY.plusMonths(6), "50");                    // another location
        long good = receive(shop, medicine, "GOOD", TODAY.plusYears(2), "4");

        List<Line> taken = fefo.issue(shop, medicine, Qty.of(4), DocRef.of("TEST"), null);

        assertThat(taken).extracting(Line::batchId).containsExactly(good);
    }

    @Test
    void allOrNothing_whenThereIsNotEnough() {
        long a = receive(shop, medicine, "A1", TODAY.plusYears(1), "3");
        long b = receive(shop, medicine, "B1", TODAY.plusYears(2), "4");

        assertThatThrownBy(() -> fefo.issue(shop, medicine, Qty.of(10), DocRef.of("TEST"), null))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(InventoryErrors.INSUFFICIENT_STOCK);
                    assertThat(e.details()).containsEntry("available", "7").containsEntry("requested", "10");
                });
        assertThat(onHand(shop, a)).isEqualTo(Qty.of(3));            // nothing was taken
        assertThat(onHand(shop, b)).isEqualTo(Qty.of(4));
    }

    @Test
    void planChangesNothing_andFlagsNearExpiry() {
        receive(shop, medicine, "NEAR", TODAY.plusMonths(1), "2");
        receive(shop, medicine, "FAR", TODAY.plusYears(2), "10");

        var plan = fefo.plan(shop, medicine, Qty.of(5));

        assertThat(plan.complete()).isTrue();
        assertThat(plan.lines()).extracting(l -> l.batchNo() + " " + l.expiryState() + " " + l.qty())
                .containsExactly("NEAR NEAR_EXPIRY 2", "FAR OK 3");
        assertThat(fefo.plan(shop, medicine, Qty.of(50)).covered()).isEqualTo(Qty.of(12));
        assertThat(fefo.plan(shop, medicine, Qty.of(50)).complete()).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dbo.stock_ledger WHERE product_id = ? AND movement_type = 'ISSUE'",
                Integer.class, medicine)).isZero();
    }

    @Test
    void itemsWithoutExpiryGoInReceiptOrder() {
        long first = receive(shop, bandage, null, null, "2");
        long second = receive(shop, bandage, null, null, "2");

        List<Line> taken = fefo.issue(shop, bandage, Qty.of(3), DocRef.of("TEST"), null);

        assertThat(taken).extracting(Line::batchId).containsExactly(first, second);
        assertThat(taken).extracting(Line::expiryState).containsOnly(ExpiryState.NONE);
    }

    @Test
    void tenCountersRaceForTwentyUnitsAcrossTwoBatches() throws Exception {
        long a = receive(shop, medicine, "RA", TODAY.plusYears(1), "8");
        long b = receive(shop, medicine, "RB", TODAY.plusYears(2), "12");

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    return fefo.issue(shop, medicine, Qty.of(3), DocRef.of("TEST"), null);
                } catch (Exception e) {
                    return e;
                }
            }));
        }
        start.countDown();
        List<Object> outcomes = new ArrayList<>();
        for (Future<Object> f : futures) outcomes.add(f.get(60, TimeUnit.SECONDS));
        pool.shutdown();

        assertThat(outcomes.stream().filter(List.class::isInstance)).hasSize(6);             // 6 × 3 = 18 of 20
        assertThat(outcomes.stream().filter(o -> !(o instanceof List))).hasSize(4)
                .allSatisfy(o -> assertThat(o).isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(InventoryErrors.INSUFFICIENT_STOCK)));
        assertThat(onHand(shop, a).isZero()).isTrue();
        assertThat(onHand(shop, b)).isEqualTo(Qty.of(2));
    }

    // ---- helpers ----

    private long receive(long location, long product, String batchNo, LocalDate expiry, String qty) {
        return stock.receive(new Receive(location, product, batchNo, null, expiry, Qty.of(qty), OPENING,
                DocRef.of("TEST"), null)).batchId();
    }

    private Qty onHand(long location, long batch) {
        return balances.findByLocationIdAndBatchId(location, batch).orElseThrow().onHand();
    }

    private long product(String kind, boolean expiryTracked) {
        String code = "FEFO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, (SELECT id FROM dbo.unit_of_measure WHERE code = 'PIECE'), 'EXEMPT', 0, 'NONE',
                        ?, 1, 0, %s)""".formatted(AUDIT), code, "Test " + code, kind, expiryTracked);
        return jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
    }
}