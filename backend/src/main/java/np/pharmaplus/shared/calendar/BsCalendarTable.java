package np.pharmaplus.shared.calendar;

import np.pharmaplus.shared.error.BusinessException;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Converts using loaded year data. No Spring, no I/O: fully unit-testable.
 * Construction validates the data and fails fast: consecutive years, 29-32 day months,
 * and each year's start = previous start + previous year's days.
 */
public final class BsCalendarTable {

    public record YearData(int year, LocalDate adStart, int[] days, CalendarStatus status) {
        public YearData {
            if (days == null || days.length != 12) {
                throw new IllegalArgumentException(year + ": need 12 month lengths");
            }
            days = days.clone();
            for (int d : days) {
                if (d < 29 || d > 32) {
                    throw new IllegalArgumentException(year + ": month length " + d + " outside 29-32");
                }
            }
        }

        public int totalDays() {
            return Arrays.stream(days).sum();
        }
    }

    private final YearData[] years;          // ascending, consecutive
    private final LocalDate endExclusive;    // day after the last loaded day

    public BsCalendarTable(List<YearData> data) {
        if (data == null || data.isEmpty()) {
            throw new IllegalStateException("No BS calendar data loaded");
        }
        this.years = data.toArray(YearData[]::new);
        for (int i = 1; i < years.length; i++) {
            YearData previous = years[i - 1];
            YearData current = years[i];
            if (current.year() != previous.year() + 1) {
                throw new IllegalStateException("BS calendar years not consecutive: " + previous.year() + " → " + current.year());
            }
            LocalDate expected = previous.adStart().plusDays(previous.totalDays());
            if (!current.adStart().equals(expected)) {
                throw new IllegalStateException("BS " + current.year() + " starts " + current.adStart()
                        + " but BS " + previous.year() + " ends the day before " + expected);
            }
        }
        YearData last = years[years.length - 1];
        this.endExclusive = last.adStart().plusDays(last.totalDays());
    }

    public BsDate toBs(LocalDate ad) {
        if (ad.isBefore(years[0].adStart()) || !ad.isBefore(endExclusive)) {
            throw outOfRange();
        }
        YearData year = yearContaining(ad);
        int offset = (int) ChronoUnit.DAYS.between(year.adStart(), ad);
        int month = 0;
        while (offset >= year.days()[month]) {
            offset -= year.days()[month];
            month++;
        }
        return new BsDate(year.year(), month + 1, offset + 1);
    }

    public LocalDate toAd(BsDate bs) {
        YearData year = year(bs.year());
        if (bs.day() > year.days()[bs.month() - 1]) {
            throw new BusinessException(CalendarErrors.INVALID_BS_DATE,
                    "That day does not exist in this month.",
                    Map.of("date", bs.toString(), "daysInMonth", year.days()[bs.month() - 1]));
        }
        int offset = bs.day() - 1;
        for (int m = 0; m < bs.month() - 1; m++) {
            offset += year.days()[m];
        }
        return year.adStart().plusDays(offset);
    }

    public int daysInMonth(int bsYear, int month) {
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("month " + month);
        }
        return year(bsYear).days()[month - 1];
    }

    public CalendarStatus statusOf(int bsYear) {
        return year(bsYear).status();
    }

    public int firstYear() { return years[0].year(); }
    public int lastYear() { return years[years.length - 1].year(); }

    private YearData year(int bsYear) {
        int index = bsYear - years[0].year();
        if (index < 0 || index >= years.length) {
            throw outOfRange();
        }
        return years[index];
    }

    /** Binary search: last year whose start is on or before the date. */
    private YearData yearContaining(LocalDate ad) {
        int low = 0;
        int high = years.length - 1;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (years[mid].adStart().isAfter(ad)) {
                high = mid - 1;
            } else {
                low = mid;
            }
        }
        return years[low];
    }

    private BusinessException outOfRange() {
        return new BusinessException(CalendarErrors.BS_DATE_OUT_OF_RANGE,
                "Nepali calendar data is not loaded for this date.",
                Map.of("minAd", years[0].adStart().toString(), "maxAd", endExclusive.minusDays(1).toString(),
                       "minBsYear", firstYear(), "maxBsYear", lastYear()));
    }
}