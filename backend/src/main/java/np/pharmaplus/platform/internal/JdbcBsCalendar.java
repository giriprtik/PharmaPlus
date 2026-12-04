package np.pharmaplus.platform.internal;

import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.calendar.BsCalendarTable;
import np.pharmaplus.shared.calendar.BsCalendarTable.YearData;
import np.pharmaplus.shared.calendar.BsDate;
import np.pharmaplus.shared.calendar.CalendarStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/**
 * BsCalendar over the bs_calendar_year table. Data is loaded once and kept in memory (it changes once a year);
 * reload() after a change. Broken data (a gap, a wrong start date) stops the application at startup.
 */
@Component
class JdbcBsCalendar implements BsCalendar {

    private static final Logger log = LoggerFactory.getLogger(JdbcBsCalendar.class);

    private static final String SELECT = """
            SELECT bs_year, ad_start_date, d01, d02, d03, d04, d05, d06, d07, d08, d09, d10, d11, d12, status
            FROM dbo.bs_calendar_year ORDER BY bs_year""";

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private volatile BsCalendarTable table;

    JdbcBsCalendar(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Fail fast: if the data doesn't add up, the application must not start and date anything. */
    @EventListener(ApplicationReadyEvent.class)
    @Order(0)
    void verifyAtStartup() {
        BsCalendarTable loaded = table();
        log.info("BS calendar loaded: {} to {}", loaded.firstYear(), loaded.lastYear());
    }

    /** Next use re-reads the table (after an admin confirms a year, or a migration adds one). */
    void reload() {
        table = null;
    }

    @Override
    public BsDate toBs(LocalDate ad) {
        return table().toBs(ad);
    }

    @Override
    public LocalDate toAd(BsDate bs) {
        return table().toAd(bs);
    }

    @Override
    public int daysInMonth(int bsYear, int month) {
        return table().daysInMonth(bsYear, month);
    }

    @Override
    public CalendarStatus statusOf(int bsYear) {
        return table().statusOf(bsYear);
    }

    @Override
    public boolean hasDataFor(int bsYear) {
        BsCalendarTable t = table();
        return bsYear >= t.firstYear() && bsYear <= t.lastYear();
    }

    @Override
    public BsDate today() {
        return toBs(LocalDate.now(clock.withZone(NEPAL)));
    }

    private BsCalendarTable table() {
        BsCalendarTable current = table;
        if (current == null) {
            synchronized (this) {
                current = table;
                if (current == null) {
                    current = load();
                    table = current;
                }
            }
        }
        return current;
    }

    private BsCalendarTable load() {
        return new BsCalendarTable(jdbc.query(SELECT, (rs, rowNum) -> {
            int[] days = new int[12];
            for (int i = 0; i < 12; i++) {
                days[i] = rs.getInt(3 + i);
            }
            return new YearData(rs.getInt("bs_year"), rs.getObject("ad_start_date", LocalDate.class), days,
                    CalendarStatus.valueOf(rs.getString("status")));
        }));
    }
}