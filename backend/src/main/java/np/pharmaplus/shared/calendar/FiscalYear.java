package np.pharmaplus.shared.calendar;

/** Nepal's fiscal year: 1 Shrawan (month 4) to the last day of Asar (month 3) of the next BS year. */
public record FiscalYear(int startYear) implements Comparable<FiscalYear> {

    public static final int FIRST_MONTH = 4;   // Shrawan

    public static FiscalYear of(BsDate date) {
        return new FiscalYear(date.month() >= FIRST_MONTH ? date.year() : date.year() - 1);
    }

    /** "2082/83", as printed on IRD documents. */
    public String label() {
        return startYear + "/" + "%02d".formatted((startYear + 1) % 100);
    }

    public BsDate firstDay() {
        return new BsDate(startYear, FIRST_MONTH, 1);
    }

    public FiscalYear next() {
        return new FiscalYear(startYear + 1);
    }

    @Override
    public int compareTo(FiscalYear other) {
        return Integer.compare(startYear, other.startYear);
    }

    @Override
    public String toString() {
        return label();
    }
}