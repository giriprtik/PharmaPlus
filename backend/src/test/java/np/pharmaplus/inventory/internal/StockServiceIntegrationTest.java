package np.pharmaplus.inventory.internal;

import np.pharmaplus.inventory.api.InventoryErrors;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockCommands.Result;
import np.pharmaplus.inventory.api.StockCommands.Transfer;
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
import org.springframework.boot.test.web.server.LocalServerPort;   // ← same import as InventorySchemaIntegrationTest
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static np.pharmaplus.inventory.api.MovementType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** StockService over a real SQL Server, including real races (ADR-021 S4, S5, S7). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StockServiceIntegrationTest extends AbstractIntegrationTest {

    private static final LocalDate EXP = LocalDate.of(2030, 6, 30);
    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";

    @LocalServerPort int port;
    @Autowired StockService stock;
    @Autowired StockBalanceRepository balances;
    @Autowired StockLedgerRepository ledger;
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
    void receivingCreatesTheBatchOnce_andTheLedgerCarriesTheRunningBalance() {
        Result first = stock.receive(receive(shop, medicine, " ab 12 ", EXP, "100", OPENING));
        Result second = stock.receive(receive(shop, medicine, "AB12", EXP, "20", RECEIPT));

        assertThat(second.batchId()).isEqualTo(first.batchId());
        assertThat(first.batchNo()).isEqualTo("AB12");
        assertThat(second.balanceAfter()).isEqualTo(Qty.of(120));
        assertThat(ledger.findByLocationIdAndBatchIdOrderByIdAsc(shop, first.batchId()))
                .extracting(e -> e.getType().name() + " " + e.getBalanceAfter())
                .containsExactly("OPENING 100", "RECEIPT 120");
    }

    @Test
    void batchRulesAreEnforced() {
        assertViolation(() -> stock.receive(receive(shop, medicine, null, EXP, "1", RECEIPT)), BatchRules.BATCH_NO_REQUIRED);
        assertViolation(() -> stock.receive(receive(shop, medicine, "AB12", null, "1", RECEIPT)), BatchRules.EXPIRY_REQUIRED);
        stock.receive(receive(shop, medicine, "AB12", EXP, "1", RECEIPT));
        assertViolation(() -> stock.receive(receive(shop, medicine, "AB12", EXP.minusMonths(1), "1", RECEIPT)),
                BatchRules.EXPIRY_MISMATCH);
        assertViolation(() -> stock.receive(receive(shop, medicine, "AB13", EXP, "1", ISSUE)),
                DefaultStockService.MOVEMENT_TYPE_INVALID);
        assertViolation(() -> stock.receive(receive(shop, medicine, "AB13", EXP, "0", RECEIPT)),
                DefaultStockService.QTY_REQUIRED);
    }

    @Test
    void itemsWithoutASupplierBatchGetAutomaticNumbers() {
        String prefix = "AUTO-" + LocalDate.now(ZoneId.of("Asia/Kathmandu")).toString().replace("-", "") + "-";
        Result a = stock.receive(receive(shop, bandage, null, null, "5", OPENING));
        Result b = stock.receive(receive(shop, bandage, "", null, "5", RECEIPT));

        assertThat(a.batchNo()).isEqualTo(prefix + "1");
        assertThat(b.batchNo()).isEqualTo(prefix + "2");
        assertThat(jdbc.queryForObject("SELECT is_auto_number FROM dbo.batch WHERE id = ?", Boolean.class, a.batchId())).isTrue();
    }

    @Test
    void issueNeverTakesMoreThanIsThere() {
        long batch = stock.receive(receive(shop, medicine, "IS1", EXP, "10", OPENING)).batchId();

        assertThat(stock.issue(issue(shop, batch, "4", ISSUE)).balanceAfter()).isEqualTo(Qty.of(6));
        assertThatThrownBy(() -> stock.issue(issue(shop, batch, "7", ISSUE)))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(InventoryErrors.INSUFFICIENT_STOCK);
                    assertThat(e.details()).containsEntry("available", "6").containsEntry("requested", "7");
                });
        assertThatThrownBy(() -> stock.issue(issue(store, batch, "1", ISSUE)))    // nothing at the store
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(InventoryErrors.INSUFFICIENT_STOCK));
    }

    @Test
    void onlyGoodStockIsSold_butAnyStockCanBeWrittenOff() {
        long quarantined = stock.receive(receive(shop, medicine, "Q1", EXP, "5", OPENING)).batchId();
        jdbc.update("UPDATE dbo.batch SET status = 'QUARANTINED' WHERE id = ?", quarantined);
        long expired = stock.receive(receive(shop, medicine, "E1", LocalDate.of(2020, 1, 31), "5", OPENING)).batchId();

        assertViolation(() -> stock.issue(issue(shop, quarantined, "1", ISSUE)), DefaultStockService.BATCH_NOT_ISSUABLE);
        assertViolation(() -> stock.issue(issue(shop, expired, "1", ISSUE)), DefaultStockService.BATCH_NOT_ISSUABLE);
        assertThat(stock.issue(issue(shop, expired, "5", ADJUSTMENT_OUT)).balanceAfter().isZero()).isTrue();
    }

    @Test
    void transferMovesStockBetweenLocationsInOneStep() {
        long batch = stock.receive(receive(store, medicine, "TR1", EXP, "50", OPENING)).batchId();

        var result = stock.transfer(new Transfer(store, shop, batch, Qty.of(20), DocRef.of("TRANSFER"), null));

        assertThat(result.fromBalanceAfter()).isEqualTo(Qty.of(30));
        assertThat(result.toBalanceAfter()).isEqualTo(Qty.of(20));
        assertThat(ledger.findByLocationIdAndBatchIdOrderByIdAsc(shop, batch)).extracting(e -> e.getType())
                .containsExactly(TRANSFER_IN);
        assertViolation(() -> stock.transfer(new Transfer(shop, shop, batch, Qty.of(1), null, null)),
                DefaultStockService.SAME_LOCATION);
        assertThatThrownBy(() -> stock.transfer(new Transfer(shop, store, batch, Qty.of(21), null, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(InventoryErrors.INSUFFICIENT_STOCK));
    }

    @Test
    void theBalanceAlwaysEqualsTheSumOfTheLedger() {
        long batch = stock.receive(receive(shop, medicine, "SUM1", EXP, "30", OPENING)).batchId();
        stock.issue(issue(shop, batch, "7", ISSUE));
        stock.receive(receive(shop, medicine, "SUM1", EXP, "5", ADJUSTMENT_IN));
        stock.issue(issue(shop, batch, "3", ADJUSTMENT_OUT));

        BigDecimal fromLedger = jdbc.queryForObject("""
                SELECT SUM(qty_in) - SUM(qty_out) FROM dbo.stock_ledger WHERE location_id = ? AND batch_id = ?""",
                BigDecimal.class, shop, batch);
        Qty onHand = balances.findByLocationIdAndBatchId(shop, batch).orElseThrow().onHand();
        assertThat(onHand).isEqualTo(Qty.of(25)).isEqualTo(new Qty(fromLedger));
    }

    // ---- races: these are the reason for S4/S5 ----

    @Test
    void twentyCountersRaceForTenUnits_exactlyTenWin_neverBelowZero() throws Exception {
        long batch = stock.receive(receive(shop, medicine, "RACE1", EXP, "10", OPENING)).batchId();

        List<Object> outcomes = race(20, () -> stock.issue(issue(shop, batch, "1", ISSUE)));

        assertThat(outcomes.stream().filter(Result.class::isInstance)).hasSize(10);
        assertThat(outcomes.stream().filter(o -> !(o instanceof Result))).hasSize(10)
                .allSatisfy(o -> assertThat(o).isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(InventoryErrors.INSUFFICIENT_STOCK)));
        assertThat(balances.findByLocationIdAndBatchId(shop, batch).orElseThrow().onHand().isZero()).isTrue();
        assertThat(ledger.findByLocationIdAndBatchIdOrderByIdAsc(shop, batch)).hasSize(11);    // opening + 10 issues
    }

    @Test
    void concurrentReceiptsWithoutBatchNumbersGetDistinctAutomaticNumbers() throws Exception {
        List<Object> outcomes = race(5, () -> stock.receive(receive(shop, bandage, null, null, "1", RECEIPT)));

        assertThat(outcomes).allSatisfy(o -> assertThat(o).isInstanceOf(Result.class));
        assertThat(outcomes.stream().map(o -> ((Result) o).batchNo()).distinct()).hasSize(5);
    }

    @Test
    void concurrentFirstReceiptsOfANewBatchCreateItOnce() throws Exception {
        List<Object> outcomes = race(5, () -> stock.receive(receive(shop, medicine, "NEW1", EXP, "2", RECEIPT)));

        assertThat(outcomes).allSatisfy(o -> assertThat(o).isInstanceOf(Result.class));
        assertThat(outcomes.stream().map(o -> ((Result) o).batchId()).distinct()).hasSize(1);
        assertThat(outcomes.stream().map(o -> ((Result) o).balanceAfter()).max(Qty::compareTo)).contains(Qty.of(10));
    }

    // ---- helpers ----

    /** Starts all tasks at the same moment; returns each result or the exception it threw. */
    private static List<Object> race(int threads, Callable<Object> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    return task.call();
                } catch (Exception e) {
                    return e;
                }
            }));
        }
        start.countDown();
        List<Object> outcomes = new ArrayList<>();
        for (Future<Object> f : futures) outcomes.add(f.get(60, TimeUnit.SECONDS));
        pool.shutdown();
        return outcomes;
    }

        private static void assertViolation(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.errorCode()).isEqualTo(InventoryErrors.INVENTORY_RULES_VIOLATED);
            assertThat(e.details().get("violations")).asInstanceOf(InstanceOfAssertFactories.LIST).contains(code);
        });
    }

    private static Receive receive(long location, long product, String batchNo, LocalDate expiry, String qty, MovementType type) {
        return new Receive(location, product, batchNo, null, expiry, Qty.of(qty), type, DocRef.of("TEST"), null);
    }

    private static Issue issue(long location, long batch, String qty, MovementType type) {
        return new Issue(location, batch, Qty.of(qty), type, DocRef.of("TEST"), null);
    }

    private long product(String kind, boolean expiryTracked) {
        String code = "STK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, (SELECT id FROM dbo.unit_of_measure WHERE code = 'PIECE'), 'EXEMPT', 0, 'NONE',
                        ?, 1, 0, %s)""".formatted(AUDIT), code, "Test " + code, kind, expiryTracked);
        return jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
    }
}