package np.pharmaplus.platform.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import np.pharmaplus.shared.calendar.CalendarStatus;
import np.pharmaplus.shared.domain.BaseEntity;

/** Only what confirming needs; the month lengths are read with plain SQL (JdbcBsCalendar). */
@Entity
@Table(name = "bs_calendar_year")
class BsCalendarYear extends BaseEntity {

    @Column(name = "bs_year", nullable = false, updatable = false)
    private Short bsYear;

    protected BsCalendarYear() {}


    Short getBsYear() { return bsYear; }

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private CalendarStatus status;

    void confirm() { this.status = CalendarStatus.OFFICIAL; }

    CalendarStatus getStatus() { return status; }
}