package np.pharmaplus.platform.internal;

import np.pharmaplus.platform.api.CalendarDtos.Readiness;
import np.pharmaplus.platform.api.CalendarDtos.ReadinessFinding;
import np.pharmaplus.platform.api.CalendarDtos.ReadinessIssue;
import np.pharmaplus.platform.api.CalendarDtos.ReadinessLevel;
import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.calendar.BsDate;
import np.pharmaplus.shared.calendar.CalendarStatus;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.shared.settings.Settings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Is the calendar ready for what's coming? Admins see the result as a banner; a daily check logs a warning.
 * Window: SettingKey.CALENDAR_REVIEW_DAYS_BEFORE days before the next 1 Baisakh.
 */
@Service
class CalendarReadinessService {

    private static final Logger log = LoggerFactory.getLogger(CalendarReadinessService.class);

    private final BsCalendar calendar;
    private final Settings settings;
    private final Clock clock;

    CalendarReadinessService(BsCalendar calendar, Settings settings, Clock clock) {
        this.calendar = calendar;
        this.settings = settings;
        this.clock = clock;
    }

    Readiness check() {
        int window = settings.intValue(SettingKey.CALENDAR_REVIEW_DAYS_BEFORE);
        LocalDate todayAd = LocalDate.now(clock.withZone(BsCalendar.NEPAL));
        BsDate today;
        try {
            today = calendar.toBs(todayAd);
        } catch (BusinessException outOfRange) {
            return new Readiness(ReadinessLevel.CRITICAL, null, window,
                    List.of(new ReadinessFinding(ReadinessIssue.TODAY_OUT_OF_RANGE, 0, null, null)));
        }

        int current = today.year();
        int next = current + 1;
        LocalDate newYear = calendar.toAd(new BsDate(current, 12, calendar.daysInMonth(current, 12))).plusDays(1);
        long daysUntil = ChronoUnit.DAYS.between(todayAd, newYear);

        List<ReadinessFinding> findings = new ArrayList<>();
        if (daysUntil <= window) {
            if (!calendar.hasDataFor(next)) {
                findings.add(new ReadinessFinding(ReadinessIssue.NEXT_YEAR_MISSING, next, newYear, daysUntil));
            } else if (calendar.statusOf(next) != CalendarStatus.OFFICIAL) {
                findings.add(new ReadinessFinding(ReadinessIssue.NEXT_YEAR_UNCONFIRMED, next, newYear, daysUntil));
            }
        }
        if (calendar.statusOf(current) != CalendarStatus.OFFICIAL) {
            findings.add(new ReadinessFinding(ReadinessIssue.CURRENT_YEAR_UNCONFIRMED, current,
                    calendar.toAd(new BsDate(current, 1, 1)), null));
        }

        ReadinessLevel level = findings.isEmpty() ? ReadinessLevel.OK
                : findings.stream().anyMatch(f -> f.issue() == ReadinessIssue.NEXT_YEAR_MISSING) ? ReadinessLevel.CRITICAL
                : ReadinessLevel.REVIEW_NEEDED;
        return new Readiness(level, today, window, findings);
    }

    /** Every day at 06:00 Nepal time, and once at startup: whoever watches the server log sees it. */
    @Scheduled(cron = "0 0 6 * * *", zone = "Asia/Kathmandu")
    @EventListener(ApplicationReadyEvent.class)
    @Order(1)   // after JdbcBsCalendar.verifyAtStartup
    void logIfAttentionNeeded() {
        Readiness readiness = check();
        if (readiness.level() == ReadinessLevel.CRITICAL) {
            log.error("BS calendar needs attention NOW: {}", readiness.findings());
        } else if (readiness.level() == ReadinessLevel.REVIEW_NEEDED) {
            log.warn("BS calendar review needed: {}", readiness.findings());
        }
    }
}