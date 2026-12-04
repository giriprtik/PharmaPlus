package np.pharmaplus.platform.internal;

import np.pharmaplus.platform.api.CalendarDtos.Readiness;
import np.pharmaplus.platform.api.CalendarDtos.ReadinessIssue;
import np.pharmaplus.platform.api.CalendarDtos.ReadinessLevel;
import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.calendar.BsCalendarTable;
import np.pharmaplus.shared.calendar.BsDate;
import np.pharmaplus.shared.calendar.CalendarStatus;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.shared.settings.TestSettings;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static np.pharmaplus.shared.calendar.CalendarStatus.OFFICIAL;
import static np.pharmaplus.shared.calendar.CalendarStatus.PROJECTED;
import static np.pharmaplus.shared.calendar.CalendarStatus.PUBLISHED_SOURCES;
import static org.assertj.core.api.Assertions.assertThat;

/** Data: BS 2082 (starts 2025-04-14) and 2083 (starts 2026-04-14), as seeded. 2084 would start 2027-04-14. */
class CalendarReadinessServiceTest {

    @Test
    void criticalWhenNextYearIsMissingInsideTheWindow() {
        Readiness r = check(OFFICIAL, OFFICIAL, "2027-03-15", 30);   // 30 days before 1 Baisakh 2084

        assertThat(r.level()).isEqualTo(ReadinessLevel.CRITICAL);
        assertThat(r.findings()).singleElement().satisfies(f -> {
            assertThat(f.issue()).isEqualTo(ReadinessIssue.NEXT_YEAR_MISSING);
            assertThat(f.bsYear()).isEqualTo(2084);
            assertThat(f.startsOn()).isEqualTo(LocalDate.parse("2027-04-14"));
            assertThat(f.daysUntil()).isEqualTo(30L);
        });
    }

    @Test
    void outsideTheWindowAMissingNextYearIsNotFlaggedYet() {
        assertThat(check(OFFICIAL, OFFICIAL, "2027-03-14", 30).level()).isEqualTo(ReadinessLevel.OK);   // 31 days
    }

    @Test
    void reviewWhenNextYearIsNotConfirmedInsideTheWindow() {
        Readiness r = check(OFFICIAL, PROJECTED, "2026-04-04", 30);   // 10 days before 1 Baisakh 2083

        assertThat(r.level()).isEqualTo(ReadinessLevel.REVIEW_NEEDED);
        assertThat(r.findings()).extracting(f -> f.issue()).containsExactly(ReadinessIssue.NEXT_YEAR_UNCONFIRMED);
    }

    @Test
    void anUnconfirmedCurrentYearIsFlaggedAllYear() {
        Readiness r = check(PUBLISHED_SOURCES, OFFICIAL, "2025-10-01", 30);

        assertThat(r.level()).isEqualTo(ReadinessLevel.REVIEW_NEEDED);
        assertThat(r.findings()).extracting(f -> f.issue()).containsExactly(ReadinessIssue.CURRENT_YEAR_UNCONFIRMED);
    }

    @Test
    void theWindowComesFromSettings() {
        assertThat(check(OFFICIAL, PROJECTED, "2026-04-04", 7).level()).isEqualTo(ReadinessLevel.OK);   // 10 > 7
    }

    @Test
    void todayOutsideTheDataIsCritical() {
        Readiness r = check(OFFICIAL, OFFICIAL, "2027-05-01", 30);

        assertThat(r.level()).isEqualTo(ReadinessLevel.CRITICAL);
        assertThat(r.findings()).extracting(f -> f.issue()).containsExactly(ReadinessIssue.TODAY_OUT_OF_RANGE);
    }

    @Test
    void todayIsTheNepalDate_notUtc() {
        // 2026-04-13T18:30Z = 2026-04-14 00:15 in Nepal = 1 Baisakh 2083 (still 13 April in UTC)
        Readiness r = readiness(OFFICIAL, OFFICIAL, Clock.fixed(Instant.parse("2026-04-13T18:30:00Z"), BsCalendar.NEPAL), 30);

        assertThat(r.today()).isEqualTo(new BsDate(2083, 1, 1));
    }

    // ---- helpers ----

    private static Readiness check(CalendarStatus y2082, CalendarStatus y2083, String nepalDate, int windowDays) {
        Clock clock = Clock.fixed(LocalDate.parse(nepalDate).atTime(10, 0).atZone(BsCalendar.NEPAL).toInstant(), BsCalendar.NEPAL);
        return readiness(y2082, y2083, clock, windowDays);
    }

    private static Readiness readiness(CalendarStatus y2082, CalendarStatus y2083, Clock clock, int windowDays) {
        BsCalendarTable table = new BsCalendarTable(List.of(
                new BsCalendarTable.YearData(2082, LocalDate.parse("2025-04-14"),
                        new int[]{31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30}, y2082),
                new BsCalendarTable.YearData(2083, LocalDate.parse("2026-04-14"),
                        new int[]{31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30}, y2083)));
        BsCalendar calendar = new BsCalendar() {
            public BsDate toBs(LocalDate ad) { return table.toBs(ad); }
            public LocalDate toAd(BsDate bs) { return table.toAd(bs); }
            public int daysInMonth(int y, int m) { return table.daysInMonth(y, m); }
            public CalendarStatus statusOf(int y) { return table.statusOf(y); }
            public boolean hasDataFor(int y) { return y >= table.firstYear() && y <= table.lastYear(); }
            public BsDate today() { return toBs(LocalDate.now(clock.withZone(NEPAL))); }
        };
        var settings = TestSettings.with(Map.of(SettingKey.CALENDAR_REVIEW_DAYS_BEFORE, String.valueOf(windowDays)));
        return new CalendarReadinessService(calendar, settings, clock).check();
    }
}