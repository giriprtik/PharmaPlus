package np.pharmaplus.shared.calendar;

import np.pharmaplus.shared.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Uses rows 2080-2083 exactly as seeded in V011. */
class BsCalendarTableTest {

    static final BsCalendarTable TABLE = new BsCalendarTable(List.of(
            year(2080, "2023-04-14", 31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30),
            year(2081, "2024-04-13", 31, 32, 31, 32, 31, 30, 30, 30, 29, 30, 29, 31),
            year(2082, "2025-04-14", 31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30),
            year(2083, "2026-04-14", 31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30)));

    @ParameterizedTest
    @CsvSource({
            "2080-01-01, 2023-04-14",   // New Year 2080
            "2081-01-01, 2024-04-13",   // New Year 2081
            "2081-04-01, 2024-07-16",   // FY 2081/82 starts
            "2082-01-01, 2025-04-14",   // New Year 2082
            "2082-03-32, 2025-07-16",   // last day of FY 2081/82 (Asar 2082 has 32 days)
            "2082-04-01, 2025-07-17",   // FY 2082/83 starts
            "2082-12-30, 2026-04-13",   // last day of 2082
            "2083-08-17, 2026-12-03"})  // the day this file was written
    void knownDates(String bs, String ad) {
        assertThat(TABLE.toAd(BsDate.parse(bs))).isEqualTo(LocalDate.parse(ad));
        assertThat(TABLE.toBs(LocalDate.parse(ad))).isEqualTo(BsDate.parse(bs));
    }

    @Test
    void everyDayRoundTrips() {
        for (LocalDate d = LocalDate.parse("2023-04-14"); d.isBefore(LocalDate.parse("2027-04-14")); d = d.plusDays(1)) {
            assertThat(TABLE.toAd(TABLE.toBs(d))).isEqualTo(d);
        }
    }

    @Test
    void fiscalYearBoundary() {
        assertThat(FiscalYear.of(BsDate.parse("2082-03-32")).label()).isEqualTo("2081/82");
        assertThat(FiscalYear.of(BsDate.parse("2082-04-01")).label()).isEqualTo("2082/83");
        assertThat(FiscalYear.of(BsDate.parse("2083-01-01")).label()).isEqualTo("2082/83");
        assertThat(new FiscalYear(2099).label()).isEqualTo("2099/00");
    }

    @Test
    void lastDayOfFiscalYear() {
        BsCalendar calendar = new TableCalendar();
        assertThat(calendar.lastDayOf(new FiscalYear(2081))).isEqualTo(BsDate.parse("2082-03-32"));
    }

    @Test
    void aDayThatDoesNotExistIsRejected() {
        assertThatThrownBy(() -> TABLE.toAd(BsDate.parse("2082-01-32")))   // Baisakh 2082 has 31 days
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(CalendarErrors.INVALID_BS_DATE));
    }

    @Test
    void outsideTheDataIsRefused_neverGuessed() {
        assertOutOfRange(() -> TABLE.toBs(LocalDate.parse("2023-04-13")));
        assertOutOfRange(() -> TABLE.toBs(LocalDate.parse("2027-04-14")));
        assertOutOfRange(() -> TABLE.toAd(BsDate.parse("2084-01-01")));
    }

    @Test
    void brokenDataFailsAtStartup() {
        assertThatThrownBy(() -> new BsCalendarTable(List.of(
                year(2080, "2023-04-14", 31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30),
                year(2081, "2024-04-14", 31, 32, 31, 32, 31, 30, 30, 30, 29, 30, 29, 31))))   // one day late
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("2081");
        assertThatThrownBy(() -> year(2080, "2023-04-14", 33, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BsCalendarTable(List.of(
                year(2080, "2023-04-14", 31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30),
                year(2082, "2025-04-14", 31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30))))   // gap
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("consecutive");
    }

    @Test
    void bsDateParsingAndOrder() {
        assertThat(BsDate.parse("2082-04-01").toString()).isEqualTo("2082-04-01");
        assertThat(BsDate.parse("2082-03-32")).isLessThan(BsDate.parse("2082-04-01"));
        assertThatThrownBy(() -> BsDate.parse("2082-13-01")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BsDate.parse("2082/04/01")).isInstanceOf(IllegalArgumentException.class);
    }

    // ---- helpers ----

    private static void assertOutOfRange(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.errorCode()).isEqualTo(CalendarErrors.BS_DATE_OUT_OF_RANGE));
    }

    private static BsCalendarTable.YearData year(int y, String start, int... days) {
        return new BsCalendarTable.YearData(y, LocalDate.parse(start), days, CalendarStatus.PUBLISHED_SOURCES);
    }

    /** Minimal BsCalendar over TABLE, to test the interface's default methods. */
    private static final class TableCalendar implements BsCalendar {
        public BsDate toBs(LocalDate ad) { return TABLE.toBs(ad); }
        public LocalDate toAd(BsDate bs) { return TABLE.toAd(bs); }
        public int daysInMonth(int y, int m) { return TABLE.daysInMonth(y, m); }
        public CalendarStatus statusOf(int y) { return TABLE.statusOf(y); }
        public BsDate today() { return TABLE.toBs(LocalDate.now(NEPAL)); }
        public boolean hasDataFor(int y) { return y >= TABLE.firstYear() && y <= TABLE.lastYear(); }
    }
}