package np.pharmaplus.platform.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.platform.api.NumberingDtos.CreateSeriesRequest;
import np.pharmaplus.platform.api.NumberingDtos.SeriesView;
import np.pharmaplus.platform.api.NumberingDtos.UpdateSeriesRequest;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.calendar.FiscalYear;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.error.CommonErrors;
import np.pharmaplus.shared.numbering.NumberPattern;
import np.pharmaplus.shared.numbering.NumberingErrors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Admin side of numbering (ADR-019). Every lookup is scoped to the company in the URL. */
@Service
@Transactional(readOnly = true)
class DocSeriesService {

    private static final String LOCK_COUNTERS = """
            SELECT next_no FROM dbo.doc_series_counter WITH (UPDLOCK, HOLDLOCK) WHERE series_id = ?""";
    private static final String NEXT_THIS_YEAR = """
            SELECT next_no FROM dbo.doc_series_counter WHERE series_id = ? AND fiscal_year = ?""";
    private static final String IN_USE = """
            SELECT CASE WHEN EXISTS (SELECT 1 FROM dbo.doc_series_counter WHERE series_id = ? AND next_no > 1)
                        THEN 1 ELSE 0 END""";

    private final DocSeriesRepository series;
    private final JdbcTemplate jdbc;
    private final OrganizationHierarchy hierarchy;
    private final BsCalendar calendar;
    private final AuditLog audit;

    DocSeriesService(DocSeriesRepository series, JdbcTemplate jdbc, OrganizationHierarchy hierarchy,
                     BsCalendar calendar, AuditLog audit) {
        this.series = series;
        this.jdbc = jdbc;
        this.hierarchy = hierarchy;
        this.calendar = calendar;
        this.audit = audit;
    }

    List<SeriesView> list(long companyId) {
        requireCompany(companyId);
        FiscalYear year = FiscalYear.of(calendar.today());
        return series.findByCompanyId(companyId).stream()
                .sorted(Comparator.comparing(DocSeries::getDocType)
                        .thenComparing(DocSeries::getBranchId, Comparator.nullsFirst(Comparator.naturalOrder())))
                .map(s -> view(s, year))
                .toList();
    }

    SeriesView get(long companyId, long seriesId) {
        return view(load(companyId, seriesId), FiscalYear.of(calendar.today()));
    }

    @Transactional
    SeriesView create(long companyId, CreateSeriesRequest request) {
        requireCompany(companyId);
        if (request.branchId() != null) {
            requireBranchInCompany(companyId, request.branchId());
        }
        NumberPattern format = NumberPattern.parse(request.pattern(), request.seqWidth());
        boolean duplicate = series.findByCompanyId(companyId).stream()
                .anyMatch(s -> s.getDocType() == request.docType() && Objects.equals(s.getBranchId(), request.branchId()));
        if (duplicate) {
            throw duplicateSeries();
        }
        DocSeries saved;
        try {
            saved = series.saveAndFlush(new DocSeries(companyId, request.branchId(), request.docType(), format));
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("uq_doc_series_scope")) {
                throw duplicateSeries();                       // two admins created the same series at once
            }
            throw e;
        }
        audit.record(AuditEvent.of(AuditAction.DOC_SERIES_CREATED).entity("DocSeries", saved.getId()).after(fields(saved)));
        return view(saved, FiscalYear.of(calendar.today()));
    }

    @Transactional
    SeriesView update(long companyId, long seriesId, UpdateSeriesRequest request) {
        DocSeries existing = load(companyId, seriesId);
        existing.assertVersion(request.version());
        NumberPattern format = NumberPattern.parse(request.pattern(), request.seqWidth());

        // Same lock a posting takes (JdbcDocumentNumbers): a posting in progress finishes first and we then see
        // "in use"; no posting can start until we commit (ADR-019 N9).
        List<Long> counters = jdbc.queryForList(LOCK_COUNTERS, Long.class, seriesId);
        if (counters.stream().anyMatch(next -> next > 1)) {
            throw new BusinessException(NumberingErrors.SERIES_IN_USE,
                    "Numbers were already issued from this series, so its format can't change.", Map.of("series", seriesId));
        }
        Map<String, Object> before = fields(existing);
        existing.changeFormat(format);
        DocSeries saved = series.saveAndFlush(existing);
        audit.record(AuditEvent.of(AuditAction.DOC_SERIES_UPDATED).entity("DocSeries", seriesId)
                .before(before).after(fields(saved)));
        return view(saved, FiscalYear.of(calendar.today()));
    }

    // ---- internals ----

    private DocSeries load(long companyId, long seriesId) {
        return series.findByIdAndCompanyId(seriesId, companyId)
                .orElseThrow(() -> BusinessException.notFound("Document series", seriesId));
    }

    private SeriesView view(DocSeries s, FiscalYear year) {
        NumberPattern format = s.format();
        List<Long> next = jdbc.queryForList(NEXT_THIS_YEAR, Long.class, s.getId(), year.startYear());
        long nextNo = next.isEmpty() ? 1 : next.get(0);
        boolean inUse = Integer.valueOf(1).equals(jdbc.queryForObject(IN_USE, Integer.class, s.getId()));
        String branchName = s.getBranchId() == null ? null
                : hierarchy.describe(AccessScope.branch(s.getBranchId())).orElse(null);
        return new SeriesView(s.getId(), s.getCompanyId(), s.getBranchId(), branchName, s.getDocType(),
                s.getPattern(), s.getSeqWidth(), year.label(),
                nextNo <= format.maxSequence() ? format.render(year, nextNo) : null,
                nextNo - 1, inUse, s.getVersion());
    }

    private void requireCompany(long companyId) {
        if (hierarchy.targetOf(AccessScope.company(companyId)).isEmpty()) {
            throw BusinessException.notFound("Company", companyId);
        }
    }

    private void requireBranchInCompany(long companyId, long branchId) {
        boolean inCompany = hierarchy.targetOf(AccessScope.branch(branchId))
                .filter(target -> Objects.equals(target.companyId(), companyId))
                .isPresent();
        if (!inCompany) {
            throw BusinessException.notFound("Branch", branchId);   // never reveal another company's branch
        }
    }

    private static Map<String, Object> fields(DocSeries s) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("companyId", s.getCompanyId());
        fields.put("branchId", s.getBranchId());
        fields.put("docType", s.getDocType().name());
        fields.put("pattern", s.getPattern());
        fields.put("seqWidth", s.getSeqWidth());
        return fields;
    }

    private static BusinessException duplicateSeries() {
        return new BusinessException(NumberingErrors.DUPLICATE_SERIES,
                "A series for this document type already exists here.");
    }
}