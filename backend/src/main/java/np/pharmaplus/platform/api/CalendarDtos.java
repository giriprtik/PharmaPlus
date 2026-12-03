package np.pharmaplus.platform.api;

import np.pharmaplus.shared.calendar.BsDate;
import np.pharmaplus.shared.calendar.CalendarStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class CalendarDtos {

    private CalendarDtos() {}

    /** One converted date. status: how far that BS year's data can be trusted (UI warns if not OFFICIAL). */
    public record DateView(BsDate bs, LocalDate ad, String fiscalYear, CalendarStatus status) {}

    /** fiscalYearEnd is null only if next year's calendar data is missing (readiness is then CRITICAL). */
    public record TodayView(BsDate bs, LocalDate ad, String fiscalYear, BsDate fiscalYearStart, BsDate fiscalYearEnd,
                            CalendarStatus status) {}

    public record MonthsView(int year, LocalDate startsOn, List<Integer> days, CalendarStatus status) {}

    public record YearView(int year, LocalDate startsOn, List<Integer> days, int totalDays, CalendarStatus status,
                           Integer version, String updatedBy, Instant updatedAt) {}

    public record ConfirmYearRequest(Integer version) {}

    public enum ReadinessLevel { OK, REVIEW_NEEDED, CRITICAL }

    public enum ReadinessIssue {
        /** Today itself is outside the loaded data: nothing can be dated. */
        TODAY_OUT_OF_RANGE,
        /** Inside the review window and next year has no data: dating stops on New Year's day. */
        NEXT_YEAR_MISSING,
        /** Inside the review window and next year isn't confirmed against the official calendar. */
        NEXT_YEAR_UNCONFIRMED,
        /** This year isn't confirmed against the official calendar (any time of year). */
        CURRENT_YEAR_UNCONFIRMED
    }

    /** daysUntil: days until that year starts (null for the current year). */
    public record ReadinessFinding(ReadinessIssue issue, int bsYear, LocalDate startsOn, Long daysUntil) {}

    public record Readiness(ReadinessLevel level, BsDate today, int windowDays, List<ReadinessFinding> findings) {}
}