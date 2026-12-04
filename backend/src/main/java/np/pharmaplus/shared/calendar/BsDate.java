package np.pharmaplus.shared.calendar;

/**
 * A Bikram Sambat date. Shape check only (month 1-12, day 1-32); whether the day exists in that month
 * depends on the calendar data, so BsCalendar.toAd validates that. Months: 1 = Baisakh … 4 = Shrawan … 12 = Chaitra.
 */
public record BsDate(int year, int month, int day) implements Comparable<BsDate> {

    public BsDate {
        if (month < 1 || month > 12 || day < 1 || day > 32) {
            throw new IllegalArgumentException("Not a BS date: " + year + "-" + month + "-" + day);
        }
    }

    /** "2082-04-01" */
    public static BsDate parse(String text) {
        String[] parts = text == null ? new String[0] : text.split("-");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Expected yyyy-mm-dd: " + text);
        }
        try {
            return new BsDate(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Expected yyyy-mm-dd: " + text);
        }
    }

    @Override
    public int compareTo(BsDate other) {
        int byYear = Integer.compare(year, other.year);
        if (byYear != 0) return byYear;
        int byMonth = Integer.compare(month, other.month);
        return byMonth != 0 ? byMonth : Integer.compare(day, other.day);
    }

    @Override
    public String toString() {
        return "%04d-%02d-%02d".formatted(year, month, day);
    }
}