package np.pharmaplus.inventory.internal;

import np.pharmaplus.inventory.api.ExpiryState;

import java.time.LocalDate;

/**
 * S6/S8. A batch is expired from the day AFTER its expiry date ("EXP 06/2027" is stored as 2027-06-30 and usable
 * through that day). Near expiry = expires within the setting's months. "today" is the Nepal business date.
 */
final class Expiry {

    private Expiry() {}

    static ExpiryState state(LocalDate expiryDate, LocalDate today, int nearExpiryMonths) {
        if (expiryDate == null) return ExpiryState.NONE;
        if (today.isAfter(expiryDate)) return ExpiryState.EXPIRED;
        if (!today.plusMonths(nearExpiryMonths).isBefore(expiryDate)) return ExpiryState.NEAR_EXPIRY;
        return ExpiryState.OK;
    }

    /** A month-only expiry ("06/2027") means the last day of that month. */
    static LocalDate endOfMonth(int year, int month) {
        return LocalDate.of(year, month, 1).plusMonths(1).minusDays(1);
    }
}