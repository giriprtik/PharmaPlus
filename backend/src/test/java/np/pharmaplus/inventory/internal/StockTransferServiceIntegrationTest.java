package np.pharmaplus.inventory.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.RequisitionDtos.CreateRequisitionRequest;
import np.pharmaplus.inventory.api.RequisitionDtos.FillRequest;
import np.pharmaplus.inventory.api.RequisitionDtos.RequisitionLineRequest;
import np.pharmaplus.inventory.api.StockCommands.DocRef;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockCommands.Valuation;
import np.pharmaplus.inventory.api.StockService;
import np.pharmaplus.inventory.api.TransferDtos.*;
import np.pharmaplus.inventory.api.TransferStatus;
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
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** ADR-025 T1–T3 through the service. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StockTransferServiceIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";

    @LocalServerPort int port;
    @Autowired StockTransferService transfers;
    @Autowired StockService stock;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransferDiscrepancyService discrepancies;
    @Autowired RequisitionService requisitions;

    private long store;       // branch A
    private long shopA;       // branch A
    private long transitA;    // branch A
    private long shopB;       // branch B (no IN_TRANSIT of its own)
    private long product;
    private long batch;

    @BeforeEach
    void data() throws Exception {
        var org = new OrganizationTestData(port, this::asAdmin);
        long company = org.createCompany();
        long branchA = org.createBranch(company);
        long branchB = org.createBranch(company);
        store = org.createLocation(company, branchA, "WAREHOUSE", false);
        shopA = org.createLocation(company, branchA, "RETAIL_STORE", true);
        transitA = org.createLocation(company, branchA, "IN_TRANSIT", false);
        shopB = org.createLocation(company, branchB, "RETAIL_STORE", true);
        jdbc.update("""
                INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                VALUES (?, NULL, 'STOCK_TRANSFER', 'TR-{FY_SHORT}-{SEQ}', 5, %s)""".formatted(AUDIT), company);
        jdbc.update("""
                INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                VALUES (?, NULL, 'STOCK_REQUISITION', 'RQ-{FY_SHORT}-{SEQ}', 5, %s)""".formatted(AUDIT), company);
        product = product();
        batch = stock.receive(new Receive(store, product, "T1", null, LocalDate.now().plusYears(1), Qty.of("100"), MovementType.RECEIPT,
                DocRef.of("TEST"), null), new Valuation(new BigDecimal("2.0000"), new BigDecimal("3.0000"))).batchId();
        signIn("ram");
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void withinABranchStockMovesAtOnce() {
        var draft = transfers.create(store, new CreateTransferRequest(shopA, "to the shelf", List.of(new TransferLineRequest(batch, new BigDecimal("30")))));
        var posted = transfers.post(store, draft.id(), draft.version());

        assertThat(posted.status()).isEqualTo(TransferStatus.POSTED);
        assertThat(posted.docNo()).startsWith("TR-");
        assertThat(onHand(store)).isEqualByComparingTo("70");
        assertThat(onHand(shopA)).isEqualByComparingTo("30");
    }

    @Test
    void betweenBranches_dispatchGoesInTransit_andACleanReceiptLandsAll() {
        var draft = transfers.create(store, new CreateTransferRequest(shopB, null, List.of(new TransferLineRequest(batch, new BigDecimal("40")))));
        var sent = transfers.dispatch(store, draft.id(), draft.version());
        assertThat(sent.status()).isEqualTo(TransferStatus.DISPATCHED);
        assertThat(onHand(transitA)).isEqualByComparingTo("40");

        signIn("sita");
        var got = transfers.receive(shopB, sent.id(), new ReceiveRequest(List.of(new ReceiveLineRequest(sent.lines().get(0).id(), new BigDecimal("40"))), sent.version()));
        assertThat(got.status()).isEqualTo(TransferStatus.RECEIVED);
        assertThat(got.receivedBy()).isEqualTo(username("sita"));
        assertThat(onHand(shopB)).isEqualByComparingTo("40");
        assertThat(onHand(transitA)).isEqualByComparingTo("0");
        assertThat(got.lines().get(0).discrepancyKind()).isNull();
    }

    @Test
    void aShortReceiptLeavesTheRestInTransitAsADiscrepancy() {
        var sent = dispatched("40");
        signIn("sita");
        var got = transfers.receive(shopB, sent.id(), new ReceiveRequest(List.of(new ReceiveLineRequest(sent.lines().get(0).id(), new BigDecimal("35"))), sent.version()));

        assertThat(onHand(shopB)).isEqualByComparingTo("35");
        assertThat(onHand(transitA)).isEqualByComparingTo("5");
        assertThat(got.lines().get(0).discrepancyKind()).isEqualTo("SHORT");
        assertThat(got.lines().get(0).discrepancyQty()).isEqualByComparingTo("5");
        assertThat(got.lines().get(0).discrepancyStatus()).isEqualTo("OPEN");
    }

    @Test
    void theDispatcherCannotReceive_andABranchWithoutTransitCannotDispatch() {
        var sent = dispatched("10");
        assertThat(codes(() -> transfers.receive(shopB, sent.id(), new ReceiveRequest(
                List.of(new ReceiveLineRequest(sent.lines().get(0).id(), new BigDecimal("10"))), sent.version()))))
                .contains("RECEIVER_IS_DISPATCHER");

        stock.receive(new Receive(shopB, product, "T2", null, LocalDate.now().plusYears(1), Qty.of("5"), MovementType.RECEIPT,
                DocRef.of("TEST"), null), new Valuation(new BigDecimal("2.0000"), new BigDecimal("3.0000")));
        long batchB = jdbc.queryForObject("SELECT id FROM dbo.batch WHERE product_id = ? AND batch_no = 'T2'", Long.class, product);
        var back = transfers.create(shopB, new CreateTransferRequest(store, null, List.of(new TransferLineRequest(batchB, new BigDecimal("5")))));
        assertThat(codes(() -> transfers.dispatch(shopB, back.id(), back.version()))).contains("TRANSIT_LOCATION_MISSING");
    }

    @Test
    void notEnoughStockRollsEverythingBack() {
        var draft = transfers.create(store, new CreateTransferRequest(shopA, null, List.of(new TransferLineRequest(batch, new BigDecimal("1000")))));
        assertThatThrownBy(() -> transfers.post(store, draft.id(), draft.version())).isInstanceOf(BusinessException.class);
        assertThat(jdbc.queryForObject("SELECT status FROM dbo.stock_transfer WHERE id = ?", String.class, draft.id())).isEqualTo("DRAFT");
        assertThat(onHand(store)).isEqualByComparingTo("100");
    }

    @Test
    void aShortageFoundLater_needsASecondPerson_thenLandsAtTheDestination() {
        long id = shortBy("40", "35");                                       // 5 short, still in transit
        signIn("sita");
        var proposed = discrepancies.propose(shopB, id, new ProposeRequest("FOUND", "box under the seat", discrepancies.get(shopB, id).version()));
        assertThat(proposed.status()).isEqualTo("PROPOSED");
        assertThat(codes(() -> discrepancies.confirm(shopB, id, new ConfirmRequest(proposed.version()))))
                .contains("CONFIRMER_IS_PROPOSER");

        signIn("hari");
        var done = discrepancies.confirm(shopB, id, new ConfirmRequest(proposed.version()));
        assertThat(done.status()).isEqualTo("RESOLVED");
        assertThat(onHand(shopB)).isEqualByComparingTo("40");
        assertThat(onHand(transitA)).isEqualByComparingTo("0");
    }

    @Test
    void aShortageWrittenOffLeavesTransitEmpty() {
        long id = shortBy("40", "35");
        signIn("sita");
        var proposed = discrepancies.propose(shopB, id, new ProposeRequest("WRITTEN_OFF", "broken", discrepancies.get(shopB, id).version()));
        signIn("hari");
        discrepancies.confirm(shopB, id, new ConfirmRequest(proposed.version()));

        assertThat(onHand(transitA)).isEqualByComparingTo("0");
        assertThat(onHand(shopB)).isEqualByComparingTo("35");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dbo.stock_ledger WHERE movement_type = 'ADJUSTMENT_OUT' AND doc_type = 'TRANSFER_DISCREPANCY' AND doc_id = ?",
                Integer.class, id)).isEqualTo(1);
    }

    @Test
    void anAcceptedExcessAddsToTheSameBatch_andTheResolutionMustFitTheKind() {
        long id = shortBy("40", "45");                                       // 5 extra arrived
        signIn("sita");
        long v = discrepancies.get(shopB, id).version();
        assertThat(codes(() -> discrepancies.propose(shopB, id, new ProposeRequest("FOUND", null, v)))).contains("RESOLUTION_INVALID");
        var proposed = discrepancies.propose(shopB, id, new ProposeRequest("ACCEPTED", "supplier packed extra", v));
        signIn("hari");
        discrepancies.confirm(shopB, id, new ConfirmRequest(proposed.version()));

        assertThat(onHand(shopB)).isEqualByComparingTo("45");
        assertThat(onHand(transitA)).isEqualByComparingTo("0");
    }

        @Test
    void aRequisitionIsFilledFefo_intoATransferDraft_andBecomesFilled() {
        long early = stock.receive(new Receive(store, product, "T0", null, LocalDate.now().plusMonths(3), Qty.of("20"), MovementType.RECEIPT,
                DocRef.of("TEST"), null), new Valuation(new BigDecimal("2.0000"), new BigDecimal("3.0000"))).batchId();
        var asked = requisitions.create(shopB, new CreateRequisitionRequest(store, "weekly", List.of(new RequisitionLineRequest(product, tablet(), new BigDecimal("60")))));
        assertThat(asked.docNo()).startsWith("RQ-");
        assertThat(asked.status()).isEqualTo(np.pharmaplus.inventory.api.RequisitionStatus.OPEN);

        var draft = requisitions.fill(store, asked.id(), new FillRequest(null, asked.version()));
        assertThat(draft.toLocationId()).isEqualTo(shopB);
        assertThat(draft.requisitionId()).isEqualTo(asked.id());
        assertThat(draft.lines()).extracting(TransferLineView::batchId).containsExactly(early, batch);      // earliest expiry first
        assertThat(draft.lines()).extracting(l -> l.qty().stripTrailingZeros().toPlainString()).containsExactly("20", "40");
        assertThat(requisitions.get(shopB, asked.id()).status()).isEqualTo(np.pharmaplus.inventory.api.RequisitionStatus.FILLED);
    }

    @Test
    void aPartFillLeavesItPartial_andCancellingTheTransferReopensIt() {
        var asked = requisitions.create(shopB, new CreateRequisitionRequest(store, null, List.of(new RequisitionLineRequest(product, tablet(), new BigDecimal("150")))));
        var draft = requisitions.fill(store, asked.id(), new FillRequest(null, asked.version()));        // only 100 in the store
        assertThat(requisitions.get(shopB, asked.id()).status()).isEqualTo(np.pharmaplus.inventory.api.RequisitionStatus.PARTIAL);
        assertThat(requisitions.get(shopB, asked.id()).lines().get(0).outstanding()).isEqualByComparingTo("50");

        transfers.cancel(store, draft.id(), draft.version());
        assertThat(requisitions.get(shopB, asked.id()).status()).isEqualTo(np.pharmaplus.inventory.api.RequisitionStatus.OPEN);
    }

    @Test
    void aRequisitionCanBeCancelledOnlyWhileNothingWasSent() {
        var sent = requisitions.create(shopB, new CreateRequisitionRequest(store, null, List.of(new RequisitionLineRequest(product, tablet(), new BigDecimal("10")))));
        requisitions.fill(store, sent.id(), new FillRequest(null, sent.version()));
        var now = requisitions.get(shopB, sent.id());
        assertThat(codes(() -> requisitions.cancel(shopB, sent.id(), now.version()))).contains("ALREADY_SENT");

        var fresh = requisitions.create(shopB, new CreateRequisitionRequest(store, null, List.of(new RequisitionLineRequest(product, tablet(), new BigDecimal("10")))));
        assertThat(requisitions.cancel(shopB, fresh.id(), fresh.version()).status()).isEqualTo(np.pharmaplus.inventory.api.RequisitionStatus.CANCELLED);
    }

    // ---- helpers ----
    private long tablet() {
        return jdbc.queryForObject("SELECT id FROM dbo.pack_unit WHERE product_id = ? AND is_base = 1", Long.class, product);
    }

    /** Dispatch `sent` (as ram), receive `arrived` (as sita); returns the discrepancy id. */
    private long shortBy(String sent, String arrived) {
        var out = dispatched(sent);
        signIn("sita");
        var got = transfers.receive(shopB, out.id(), new ReceiveRequest(List.of(new ReceiveLineRequest(out.lines().get(0).id(), new BigDecimal(arrived))), out.version()));
        signIn("ram");
        return got.lines().get(0).discrepancyId();
    }

    private TransferView dispatched(String qty) {
        var draft = transfers.create(store, new CreateTransferRequest(shopB, null, List.of(new TransferLineRequest(batch, new BigDecimal(qty)))));
        return transfers.dispatch(store, draft.id(), draft.version());
    }

    private final Map<String, String> usernames = new HashMap<>();

    private String username(String name) {
        return usernames.computeIfAbsent(name, n -> unique(n));
    }

    private void signIn(String name) {
        var principal = new PharmaUserPrincipal(1L, username(name), name, null, true, false, false,
                Map.of("inventory.transfer", Set.of(AccessScope.global())));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    @SuppressWarnings("unchecked")
    private static List<String> codes(Runnable action) {
        try {
            action.run();
        } catch (BusinessException e) {
            return (List<String>) e.details().get("violations");
        }
        throw new AssertionError("expected a refusal");
    }

    private BigDecimal onHand(long locationId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(sb.qty_on_hand), 0) FROM dbo.stock_balance sb JOIN dbo.batch b ON b.id = sb.batch_id
                WHERE sb.location_id = ? AND b.product_id = ?""", BigDecimal.class, locationId, product);
    }

    private long product() {
        String code = "TRF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO dbo.product (code, name, kind, base_unit_id, vat_category, prescription_required, controlled_class,
                                         expiry_tracked, is_active, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 'MEDICINE', (SELECT id FROM dbo.unit_of_measure WHERE code = 'TABLET'), 'EXEMPT', 0, 'NONE',
                        1, 1, 0, %s)""".formatted(AUDIT), code, "Movol " + code);
        long id = jdbc.queryForObject("SELECT id FROM dbo.product WHERE code = ?", Long.class, code);
        jdbc.update("""
                INSERT INTO dbo.pack_unit (product_id, name, base_qty, is_base, sellable, purchasable, is_default_sale,
                                           is_default_purchase, is_active, created_at, created_by, updated_at, updated_by)
                VALUES (?, 'Tablet', 1, 1, 1, 0, 1, 0, 1, %s)""".formatted(AUDIT), id);
        return id;
    }
}