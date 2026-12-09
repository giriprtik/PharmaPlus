package np.pharmaplus.inventory.api;

/** ck_batch_status. "Expired" is not a status: it's derived from the date (S6). */
public enum BatchStatus {
    AVAILABLE, QUARANTINED, RECALLED, BLOCKED;

    /** Only AVAILABLE batches can be sold or issued (and only if not expired). */
    public boolean allowsIssue() { return this == AVAILABLE; }
}