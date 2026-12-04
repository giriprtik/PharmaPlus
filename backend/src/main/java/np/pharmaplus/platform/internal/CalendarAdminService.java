package np.pharmaplus.platform.internal;

import np.pharmaplus.platform.api.CalendarDtos.YearView;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.calendar.CalendarStatus;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.error.CommonErrors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Admin view of the calendar years, and confirming a year against the printed official calendar. */
@Service
class CalendarAdminService {

    private static final String SELECT = """
            SELECT bs_year, ad_start_date, d01, d02, d03, d04, d05, d06, d07, d08, d09, d10, d11, d12,
                   status, version, updated_by, updated_at
            FROM dbo.bs_calendar_year""";

    private final BsCalendarYearRepository years;
    private final JdbcTemplate jdbc;
    private final JdbcBsCalendar calendar;
    private final AuditLog audit;

    CalendarAdminService(BsCalendarYearRepository years, JdbcTemplate jdbc, JdbcBsCalendar calendar, AuditLog audit) {
        this.years = years;
        this.jdbc = jdbc;
        this.calendar = calendar;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    List<YearView> list() {
        return jdbc.query(SELECT + " ORDER BY bs_year", CalendarAdminService::view);
    }

    /**
     * Mark a year OFFICIAL after checking it against the printed calendar. Idempotent: confirming an OFFICIAL year
     * changes nothing and writes no audit entry. Wrong numbers are NOT fixed here (F71): don't confirm, call support.
     */
    @Transactional
    YearView confirm(int year, Integer expectedVersion) {
        if (year < 2000 || year > 2200) {
            throw notFound(year);
        }
        BsCalendarYear row = years.findByBsYear((short) year).orElseThrow(() -> notFound(year));
        if (!Objects.equals(row.getVersion(), expectedVersion)) {
            throw new ObjectOptimisticLockingFailureException(BsCalendarYear.class, year);
        }
        if (row.getStatus() != CalendarStatus.OFFICIAL) {
            String before = row.getStatus().name();
            row.confirm();
            years.saveAndFlush(row);
            audit.record(AuditEvent.of(AuditAction.CALENDAR_YEAR_CONFIRMED).entity("BsCalendarYear", year)
                    .before(Map.of("status", before)).after(Map.of("status", CalendarStatus.OFFICIAL.name())));
            reloadAfterCommit();
        }
        return jdbc.queryForObject(SELECT + " WHERE bs_year = ?", CalendarAdminService::view, year);
    }

    private void reloadAfterCommit() {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                calendar.reload();
            }
        });
    }

    private static YearView view(ResultSet rs, int rowNum) throws SQLException {
        List<Integer> days = new ArrayList<>(12);
        for (int i = 0; i < 12; i++) {
            days.add(rs.getInt(3 + i));
        }
        LocalDateTime updatedAt = rs.getObject("updated_at", LocalDateTime.class);
        return new YearView(rs.getInt("bs_year"), rs.getObject("ad_start_date", LocalDate.class), days,
                days.stream().mapToInt(Integer::intValue).sum(), CalendarStatus.valueOf(rs.getString("status")),
                rs.getInt("version"), rs.getString("updated_by"),
                updatedAt == null ? null : updatedAt.toInstant(ZoneOffset.UTC));
    }

    private static BusinessException notFound(int year) {
        return new BusinessException(CommonErrors.NOT_FOUND, "No calendar data for that year.", Map.of("year", year));
    }
}