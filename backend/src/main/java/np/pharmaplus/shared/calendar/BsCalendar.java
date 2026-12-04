package np.pharmaplus.shared.calendar;

import java.time.LocalDate;
import java.time.ZoneId;

/** BS ↔ AD and fiscal years. Implemented in platform.internal from the bs_calendar_year table. */
public interface BsCalendar {

    /** Business dates are Nepal dates: a sale at 00:30 NPT is "today" in Nepal even though it's yesterday in UTC. */
    ZoneId NEPAL = ZoneId.of("Asia/Kathmandu");

    BsDate toBs(LocalDate ad);

    LocalDate toAd(BsDate bs);

    int daysInMonth(int bsYear, int month);

    CalendarStatus statusOf(int bsYear);

    /** Today's date in Nepal. */
    BsDate today();

    /** True if calendar data exists for that BS year. */
    boolean hasDataFor(int bsYear);

    default FiscalYear fiscalYearOf(BsDate date) {
        return FiscalYear.of(date);
    }

    /** Last day of Asar of the following BS year. */
    default BsDate lastDayOf(FiscalYear year) {
        int endYear = year.startYear() + 1;
        return new BsDate(endYear, FiscalYear.FIRST_MONTH - 1, daysInMonth(endYear, FiscalYear.FIRST_MONTH - 1));
    }
}