package np.pharmaplus.platform.internal;

import np.pharmaplus.platform.api.CalendarDtos.ConfirmYearRequest;
import np.pharmaplus.platform.api.CalendarDtos.DateView;
import np.pharmaplus.platform.api.CalendarDtos.MonthsView;
import np.pharmaplus.platform.api.CalendarDtos.Readiness;
import np.pharmaplus.platform.api.CalendarDtos.TodayView;
import np.pharmaplus.platform.api.CalendarDtos.YearView;
import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.calendar.BsDate;
import np.pharmaplus.shared.calendar.FiscalYear;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.error.CommonErrors;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/calendar")
class CalendarController {

    private final BsCalendar calendar;
    private final CalendarReadinessService readiness;
    private final CalendarAdminService admin;

    CalendarController(BsCalendar calendar, CalendarReadinessService readiness, CalendarAdminService admin) {
        this.calendar = calendar;
        this.readiness = readiness;
        this.admin = admin;
    }

    // ---- any signed-in user ----

    @GetMapping("/today")
    TodayView today() {
        BsDate bs = calendar.today();
        FiscalYear fy = calendar.fiscalYearOf(bs);
        BsDate fyEnd;
        try {
            fyEnd = calendar.lastDayOf(fy);
        } catch (BusinessException nextYearMissing) {
            fyEnd = null;                                   // readiness reports this as CRITICAL
        }
        return new TodayView(bs, calendar.toAd(bs), fy.label(), fy.firstDay(), fyEnd, calendar.statusOf(bs.year()));
    }

    /** ?date=2025-07-17 */
    @GetMapping("/to-bs")
    DateView toBs(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return view(calendar.toBs(date), date);
    }

    /** ?date=2082-04-01 (BS) */
    @GetMapping("/to-ad")
    DateView toAd(@RequestParam String date) {
        BsDate bs = parse(date);
        return view(bs, calendar.toAd(bs));
    }

    /** Month lengths for a BS year: what a date picker needs. */
    @GetMapping("/years/{year}/months")
    MonthsView months(@PathVariable int year) {
        List<Integer> days = new ArrayList<>(12);
        for (int m = 1; m <= 12; m++) {
            days.add(calendar.daysInMonth(year, m));
        }
        return new MonthsView(year, calendar.toAd(new BsDate(year, 1, 1)), days, calendar.statusOf(year));
    }

    // ---- admins ----

    @GetMapping("/readiness")
    Readiness readiness() {
        return readiness.check();
    }

    @GetMapping("/years")
    List<YearView> years() {
        return admin.list();
    }

    @PostMapping("/years/{year}/confirm")
    YearView confirm(@PathVariable int year, @RequestBody ConfirmYearRequest body) {
        return admin.confirm(year, body.version());
    }

    private DateView view(BsDate bs, LocalDate ad) {
        return new DateView(bs, ad, calendar.fiscalYearOf(bs).label(), calendar.statusOf(bs.year()));
    }

    private static BsDate parse(String text) {
        try {
            return BsDate.parse(text);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(CommonErrors.VALIDATION_FAILED, "Use a BS date like 2082-04-01.",
                    Map.of("field", "date"));
        }
    }
}