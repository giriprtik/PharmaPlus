package np.pharmaplus.inventory.internal;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** S7: AUTO-yyyyMMdd-n, n counting up per product and day. Marked is_auto_number on the batch. */
final class AutoBatchNumber {

    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;   // yyyyMMdd

    private AutoBatchNumber() {}

    static String prefix(LocalDate day) {
        return "AUTO-" + DAY.format(day) + "-";
    }

    static String of(LocalDate day, int sequence) {
        if (sequence < 1) throw new IllegalArgumentException("sequence starts at 1");
        return prefix(day) + sequence;
    }

    /** The next sequence after the highest existing one for that prefix (e.g. "AUTO-20261209-7" → 8). */
    static int next(String highestExisting, LocalDate day) {
        if (highestExisting == null) return 1;
        String prefix = prefix(day);
        if (!highestExisting.startsWith(prefix)) return 1;
        return Integer.parseInt(highestExisting.substring(prefix.length())) + 1;
    }
}