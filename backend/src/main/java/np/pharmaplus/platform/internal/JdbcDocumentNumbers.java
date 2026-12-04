package np.pharmaplus.platform.internal;

import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.calendar.BsDate;
import np.pharmaplus.shared.calendar.FiscalYear;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.numbering.DocType;
import np.pharmaplus.shared.numbering.DocumentNumber;
import np.pharmaplus.shared.numbering.DocumentNumbers;
import np.pharmaplus.shared.numbering.NumberPattern;
import np.pharmaplus.shared.numbering.NumberingErrors;
import org.springframework.data.domain.AuditorAware;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Gap-free numbering (ADR-019). Inside the caller's transaction:
 * 1) pick the series (branch beats company), 2) make sure this fiscal year's counter exists (range-locked, so two
 * first postings of the year can't both create it), 3) UPDATE ... OUTPUT the number (row lock until commit).
 * A rollback undoes the increment, so no number is ever skipped.
 */
@Component
class JdbcDocumentNumbers implements DocumentNumbers {

    private static final String FIND_SERIES = """
        SELECT TOP 1 id FROM dbo.doc_series
        WHERE company_id = ? AND doc_type = ? AND (branch_id = ? OR branch_id IS NULL)
        ORDER BY CASE WHEN branch_id IS NULL THEN 1 ELSE 0 END""";
    private static final String READ_FORMAT = "SELECT pattern, seq_width FROM dbo.doc_series WHERE id = ?";

    private static final String LOCK_COUNTER = """
            SELECT 1 FROM dbo.doc_series_counter WITH (UPDLOCK, HOLDLOCK) WHERE series_id = ? AND fiscal_year = ?""";
    private static final String CREATE_COUNTER = """
            INSERT INTO dbo.doc_series_counter (series_id, fiscal_year, next_no, created_at, created_by, updated_at, updated_by)
            VALUES (?, ?, 1, SYSUTCDATETIME(), ?, SYSUTCDATETIME(), ?)""";
    private static final String TAKE_NUMBER = """
            UPDATE dbo.doc_series_counter
            SET next_no = next_no + 1, version = version + 1, updated_at = SYSUTCDATETIME(), updated_by = ?
            OUTPUT deleted.next_no
            WHERE series_id = ? AND fiscal_year = ?""";

    private record Series(long id, NumberPattern pattern) {}

    private final JdbcTemplate jdbc;
    private final BsCalendar calendar;
    private final AuditorAware<String> auditor;

    JdbcDocumentNumbers(JdbcTemplate jdbc, BsCalendar calendar, AuditorAware<String> auditor) {
        this.jdbc = jdbc;
        this.calendar = calendar;
        this.auditor = auditor;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DocumentNumber next(long companyId, Long branchId, DocType type, BsDate documentDate) {
        calendar.toAd(documentDate);                          // a date that doesn't exist → INVALID_BS_DATE
        long seriesId = findSeriesId(companyId, branchId, type);
        FiscalYear year = FiscalYear.of(documentDate);
        String actor = auditor.getCurrentAuditor().orElse("system");

        List<Integer> existing = jdbc.queryForList(LOCK_COUNTER, Integer.class, seriesId, year.startYear());
        if (existing.isEmpty()) {
            jdbc.update(CREATE_COUNTER, seriesId, year.startYear(), actor, actor);
        }
        // Read the format only now, under the counter lock: a concurrent pattern change (DocSeriesService.update)
        // takes the same lock, so either it committed before us (we use the new format) or it waits and then sees "in use".
        NumberPattern format = jdbc.queryForObject(READ_FORMAT,
                (rs, n) -> NumberPattern.parse(rs.getString("pattern"), rs.getInt("seq_width")), seriesId);
        Long sequence = jdbc.queryForObject(TAKE_NUMBER, Long.class, actor, seriesId, year.startYear());

        if (sequence == null || sequence > format.maxSequence()) {
            throw new BusinessException(NumberingErrors.SERIES_EXHAUSTED,
                    "This number series is full for the fiscal year. Ask an administrator to set up a wider series.",
                    Map.of("series", seriesId, "fiscalYear", year.label(), "max", format.maxSequence()));
        }
        return new DocumentNumber(format.render(year, sequence), sequence, year, seriesId);
    }

    private long findSeriesId(long companyId, Long branchId, DocType type) {
        List<Long> found = jdbc.queryForList(FIND_SERIES, Long.class, companyId, type.name(), branchId);
        if (found.isEmpty()) {
            throw new BusinessException(NumberingErrors.SERIES_NOT_CONFIGURED,
                    "No document number series is set up for this document type.", Map.of("docType", type.name()));
        }
        return found.get(0);
    }
}