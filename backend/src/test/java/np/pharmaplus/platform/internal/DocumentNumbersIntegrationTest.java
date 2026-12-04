package np.pharmaplus.platform.internal;

import np.pharmaplus.shared.calendar.BsDate;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.numbering.DocType;
import np.pharmaplus.shared.numbering.DocumentNumber;
import np.pharmaplus.shared.numbering.DocumentNumbers;
import np.pharmaplus.shared.numbering.NumberingErrors;
import np.pharmaplus.support.AbstractIntegrationTest;
import np.pharmaplus.support.OrganizationTestData;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** ADR-019: gap-free, per fiscal year, branch beats company, inside the posting transaction only. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DocumentNumbersIntegrationTest extends AbstractIntegrationTest {

    private static final BsDate FY_2082_83 = new BsDate(2082, 8, 1);
    private static final BsDate LAST_DAY_OF_FY_2081_82 = new BsDate(2082, 3, 32);
    private static final BsDate FIRST_DAY_OF_FY_2083_84 = new BsDate(2083, 4, 1);

    @Autowired DocumentNumbers numbers;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;

    @Test
    void numbersStartAtOneEachFiscalYearAndAreSequential() throws Exception {
        long company = createCompany();
        series(company, null, DocType.SALES_INVOICE, "SI-{FY_SHORT}-{SEQ}", 6);

        assertThat(take(company, null, DocType.SALES_INVOICE, FY_2082_83).value()).isEqualTo("SI-82/83-000001");
        assertThat(take(company, null, DocType.SALES_INVOICE, FY_2082_83).value()).isEqualTo("SI-82/83-000002");
        assertThat(take(company, null, DocType.SALES_INVOICE, LAST_DAY_OF_FY_2081_82).value()).isEqualTo("SI-81/82-000001");
        assertThat(take(company, null, DocType.SALES_INVOICE, FIRST_DAY_OF_FY_2083_84).value()).isEqualTo("SI-83/84-000001");
        assertThat(take(company, null, DocType.SALES_INVOICE, FY_2082_83).sequence()).isEqualTo(3);
    }

    @Test
    void aRolledBackPostingGivesItsNumberBack_noGaps() throws Exception {
        long company = createCompany();
        series(company, null, DocType.SALES_INVOICE, "SI-{FY}-{SEQ}", 4);
        take(company, null, DocType.SALES_INVOICE, FY_2082_83);                       // 0001

        tx.executeWithoutResult(status -> {
            numbers.next(company, null, DocType.SALES_INVOICE, FY_2082_83);         // 0002, then the posting fails
            status.setRollbackOnly();
        });

        assertThat(take(company, null, DocType.SALES_INVOICE, FY_2082_83).value()).isEqualTo("SI-2082/83-0002");
    }

    @Test
    void aBranchSeriesWinsOverTheCompanySeries() throws Exception {
        long company = createCompany();
        long withOwn = createBranch(company);
        long without = createBranch(company);
        series(company, null, DocType.SALES_INVOICE, "SI-{FY_SHORT}-{SEQ}", 5);
        series(company, withOwn, DocType.SALES_INVOICE, "THM-{FY_SHORT}-{SEQ}", 5);

        assertThat(take(company, withOwn, DocType.SALES_INVOICE, FY_2082_83).value()).isEqualTo("THM-82/83-00001");
        assertThat(take(company, without, DocType.SALES_INVOICE, FY_2082_83).value()).isEqualTo("SI-82/83-00001");
        assertThat(take(company, null, DocType.SALES_INVOICE, FY_2082_83).value()).isEqualTo("SI-82/83-00002");
    }

    @Test
    void eachDocumentTypeHasItsOwnSeries_andAMissingOneIsAClearError() throws Exception {
        long company = createCompany();
        series(company, null, DocType.SALES_INVOICE, "SI-{FY_SHORT}-{SEQ}", 5);

        assertThatThrownBy(() -> take(company, null, DocType.SALES_RETURN, FY_2082_83))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(NumberingErrors.SERIES_NOT_CONFIGURED));
    }

    @Test
    void aFullSeriesIsAnError_andTheCounterDoesNotMove() throws Exception {
        long company = createCompany();
        long seriesId = series(company, null, DocType.STOCK_ADJUSTMENT, "SA-{FY_SHORT}-{SEQ}", 1);
        for (int i = 1; i <= 9; i++) {
            take(company, null, DocType.STOCK_ADJUSTMENT, FY_2082_83);
        }

        assertThatThrownBy(() -> take(company, null, DocType.STOCK_ADJUSTMENT, FY_2082_83))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(NumberingErrors.SERIES_EXHAUSTED));
        assertThat(jdbc.queryForObject("SELECT next_no FROM dbo.doc_series_counter WHERE series_id = ? AND fiscal_year = 2082",
                Long.class, seriesId)).isEqualTo(10L);
    }

    @Test
    void outsideATransactionItRefuses() throws Exception {
        long company = createCompany();
        series(company, null, DocType.SALES_INVOICE, "SI-{FY_SHORT}-{SEQ}", 5);

        assertThatThrownBy(() -> numbers.next(company, null, DocType.SALES_INVOICE, FY_2082_83))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void aDateThatDoesNotExistIsRejected() throws Exception {
        long company = createCompany();
        series(company, null, DocType.SALES_INVOICE, "SI-{FY_SHORT}-{SEQ}", 5);

        assertThatThrownBy(() -> take(company, null, DocType.SALES_INVOICE, new BsDate(2082, 1, 32)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void parallelPostingsNeverShareOrSkipANumber() throws Exception {
        long company = createCompany();
        series(company, null, DocType.SALES_INVOICE, "SI-{FY_SHORT}-{SEQ}", 6);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Long>> postings = new ArrayList<>();
            for (int i = 0; i < 200; i++) {
                postings.add(() -> take(company, null, DocType.SALES_INVOICE, FY_2082_83).sequence());
            }
            Set<Long> issued = new TreeSet<>();
            for (Future<Long> f : pool.invokeAll(postings)) {
                issued.add(f.get());
            }
            assertThat(issued).hasSize(200);                                  // no duplicates
            assertThat(issued).first().isEqualTo(1L);
            assertThat(issued).last().isEqualTo(200L);                       // no gaps
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void theApplicationCannotDeleteSeriesOrCounters() throws Exception {
        long company = createCompany();
        long seriesId = series(company, null, DocType.SALES_INVOICE, "SI-{FY_SHORT}-{SEQ}", 5);
        take(company, null, DocType.SALES_INVOICE, FY_2082_83);

        assertThatThrownBy(() -> jdbc.update("DELETE FROM dbo.doc_series_counter WHERE series_id = ?", seriesId))
                .hasMessageContaining("DELETE");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM dbo.doc_series WHERE id = ?", seriesId))
                .hasMessageContaining("DELETE");
    }

    @Test
    void everyDocTypeIsAllowedByTheDatabase() throws Exception {
        long company = createCompany();
        for (DocType type : DocType.values()) {
            series(company, null, type, "X-{FY_SHORT}-{SEQ}", 4);
        }
    }

    // ---- helpers ----

    private DocumentNumber take(long company, Long branch, DocType type, BsDate date) {
        return tx.execute(status -> numbers.next(company, branch, type, date));
    }

    /** Until the admin API (6c), series are created directly. */
    private long series(long company, Long branch, DocType type, String pattern, int width) {
        return jdbc.queryForObject("""
                INSERT INTO dbo.doc_series (company_id, branch_id, doc_type, pattern, seq_width, created_at, created_by, updated_at, updated_by)
                OUTPUT inserted.id
                VALUES (?, ?, ?, ?, ?, SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test')""",
                Long.class, company, branch, type.name(), pattern, width);
    }

    // ---- organization data (shared fixture, F-T1) ----

    @Value("${local.server.port}") int port;

    private long createCompany() throws Exception {
        return new OrganizationTestData(port, this::asAdmin).createCompany();
    }

    private long createBranch(long companyId) throws Exception {
        return new OrganizationTestData(port, this::asAdmin).createBranch(companyId);
    }
}