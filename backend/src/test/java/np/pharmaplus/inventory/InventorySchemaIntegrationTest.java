package np.pharmaplus.inventory;

import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.support.OrganizationTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;   // ← same import as CatalogMastersIntegrationTest
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V018 rules that hold even if the service has a bug (ADR-021). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InventorySchemaIntegrationTest extends AbstractIntegrationTest {

    private static final String LOCATION_TYPE = "RETAIL_STORE";
    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;

    private long locationId;
    private long productId;
    private long otherProductId;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        locationId = org.createLocation(company, org.createBranch(company), LOCATION_TYPE, true);
        productId = product();
        otherProductId = product();
    }

    @Test
    void batchNumbersAreUniquePerProduct_normalised_andDatesInOrder() {
        batch(productId, "B-2026/01.A", null, null);
        assertThat(batch(otherProductId, "B-2026/01.A", null, null)).isPositive();          // other product: fine

        assertThatThrownBy(() -> batch(productId, "B-2026/01.A", null, null)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> batch(productId, "lower", null, null)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> batch(productId, "A B", null, null)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> batch(productId, "---", null, null)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> batch(productId, "D1", LocalDate.of(2027, 6, 1), LocalDate.of(2027, 1, 1)))
                .isInstanceOf(DataIntegrityViolationException.class);                       // made after expiry
        assertThatThrownBy(() -> jdbc.update("UPDATE dbo.batch SET status = 'EXPIRED' WHERE product_id = ?", productId))
                .isInstanceOf(DataIntegrityViolationException.class);                       // derived, never stored
    }

    @Test
    void ledgerRowsMoveOneWay_matchingTheirType_andNeverBelowZero() {
        long b = batch(productId, "L1", null, null);
        ledger(b, productId, "OPENING", "10", "0", "10");
        ledger(b, productId, "ISSUE", "0", "4", "6");

        assertThatThrownBy(() -> ledger(b, productId, "ISSUE", "3", "0", "9")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> ledger(b, productId, "OPENING", "0", "3", "3")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> ledger(b, productId, "RECEIPT", "0", "0", "6")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> ledger(b, productId, "RECEIPT", "1", "1", "6")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> ledger(b, productId, "ISSUE", "0", "7", "-1")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> ledger(b, productId, "SALE", "0", "1", "5")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void balanceNeverNegative_reservedWithinOnHand_oneRowPerBatchAndLocation() {
        long b = batch(productId, "BAL1", null, null);
        balance(b, productId, "5", "2");

        assertThatThrownBy(() -> balance(b, productId, "1", "0")).isInstanceOf(DataIntegrityViolationException.class);
        long b2 = batch(productId, "BAL2", null, null);
        assertThatThrownBy(() -> balance(b2, productId, "-1", "0")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> balance(b2, productId, "1", "2")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void ledgerAndBalanceCannotClaimTheWrongProductForABatch() {
        long b = batch(productId, "FK1", null, null);
        assertThatThrownBy(() -> ledger(b, otherProductId, "OPENING", "1", "0", "1"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> balance(b, otherProductId, "1", "0"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void historyCannotBeRewritten_batchesAndBalancesCannotBeDeleted() {
        long b = batch(productId, "DENY1", null, null);
        ledger(b, productId, "OPENING", "1", "0", "1");
        balance(b, productId, "1", "0");

        assertThatThrownBy(() -> jdbc.update("UPDATE dbo.stock_ledger SET qty_in = 2 WHERE batch_id = ?", b))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("UPDATE permission was denied");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM dbo.stock_ledger WHERE batch_id = ?", b))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("DELETE permission was denied");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM dbo.stock_balance WHERE batch_id = ?", b))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("DELETE permission was denied");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM dbo.batch WHERE id = ?", b))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("DELETE permission was denied");
    }

    @Test
    void everyJavaEnumValueIsAcceptedByTheDatabase() {
        for (var status : np.pharmaplus.inventory.api.BatchStatus.values()) {
            long b = batch(productId, "ST-" + status.ordinal(), null, null);
            jdbc.update("UPDATE dbo.batch SET status = ? WHERE id = ?", status.name(), b);
        }
        long b = batch(productId, "MT1", null, null);
        for (var type : np.pharmaplus.inventory.api.MovementType.values()) {
            ledger(b, productId, type.name(), type.isInbound() ? "1" : "0", type.isInbound() ? "0" : "1", "5");
        }
    }

    @Test
    void stockDocumentsEnforceFourEyesAndAreNeverDeleted() throws Exception {
        long doc = insertDocument("ADJUSTMENT", "DRAFT", null, null, null);

        // posting with the submitter as approver fails at the database, whatever the code does
        assertThatThrownBy(() -> jdbc.update("""
                UPDATE dbo.stock_document SET status = 'POSTED', doc_no = 'ADJ-T1', submitted_by = 'ram', decided_by = 'RAM'
                WHERE id = ?""", doc)).isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("""
                UPDATE dbo.stock_document SET status = 'POSTED', doc_no = 'ADJ-T1', submitted_by = 'ram', decided_by = 'sita'
                WHERE id = ?""", doc);

        assertThatThrownBy(() -> jdbc.update("DELETE FROM dbo.stock_document WHERE id = ?", doc))
                .isInstanceOf(DataAccessException.class);                                  // DENY DELETE
        assertThatThrownBy(() -> insertDocument("OPENING", "SUBMITTED", "OPN-T1", "ram", null))
                .isInstanceOf(DataIntegrityViolationException.class);                     // opening never waits
    }

    // ---- helpers: raw SQL on purpose, to test the database rules without the service ----

    private static final String DOC_AUDIT = "0, SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";   // version + audit

    /** A bare stock_document row at a fresh location (no service, no rules: tests the table itself). */
    private long insertDocument(String type, String status, String docNo, String submittedBy, String decidedBy)
            throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long location = org.createLocation(company, org.createBranch(company), "RETAIL_STORE", true);
        jdbc.update("""
                INSERT INTO dbo.stock_document (doc_type, doc_no, company_id, location_id, status, submitted_by, decided_by,
                                                version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, %s)""".formatted(DOC_AUDIT),
                type, docNo, company, location, status, submittedBy, decidedBy);
        return jdbc.queryForObject("SELECT MAX(id) FROM dbo.stock_document WHERE location_id = ?", Long.class, location);
    }

    private long product() {
        String code = "INV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'GENERAL', (SELECT id FROM dbo.unit_of_measure WHERE code = 'PIECE'), 'STANDARD', 0, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Test " + code);
        return jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
    }

    private long batch(long product, String batchNo, LocalDate mfg, LocalDate expiry) {
        return jdbc.queryForObject("""
                INSERT INTO dbo.batch (product_id, batch_no, mfg_date, expiry_date, created_at, created_by, updated_at, updated_by)
                OUTPUT INSERTED.id VALUES (?, ?, ?, ?, %s)""".formatted(AUDIT), Long.class, product, batchNo, mfg, expiry);
    }

    private void ledger(long batch, long product, String type, String in, String out, String after) {
        jdbc.update("""
                INSERT INTO dbo.stock_ledger (location_id, batch_id, product_id, movement_type, qty_in, qty_out, balance_after,
                                              doc_type, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'TEST', %s)""".formatted(AUDIT),
                locationId, batch, product, type, new java.math.BigDecimal(in), new java.math.BigDecimal(out),
                new java.math.BigDecimal(after));
    }

    private void balance(long batch, long product, String onHand, String reserved) {
        jdbc.update("""
                INSERT INTO dbo.stock_balance (location_id, batch_id, product_id, qty_on_hand, qty_reserved,
                                               created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, ?, ?, %s)""".formatted(AUDIT),
                locationId, batch, product, new java.math.BigDecimal(onHand), new java.math.BigDecimal(reserved));
    }
}