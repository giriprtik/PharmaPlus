package np.pharmaplus.shared.calendar;

/** How much a year's month data can be trusted. Shown in the UI for dates in non-OFFICIAL years. */
public enum CalendarStatus {
    /** Checked against the printed official calendar. */
    OFFICIAL,
    /** Independent published datasets agree; not yet checked by us. */
    PUBLISHED_SOURCES,
    /** Future year: not officially published, or sources disagree. */
    PROJECTED
}