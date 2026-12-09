// AdjustmentReason.java
package np.pharmaplus.inventory.api;

/** ADR-021 S16. A null direction means either way. */
public enum AdjustmentReason {
    DAMAGED(Direction.OUT), EXPIRED(Direction.OUT), LOST(Direction.OUT), THEFT(Direction.OUT),
    FOUND(Direction.IN),
    COUNT_CORRECTION(null), OTHER(null);

    private final Direction only;

    AdjustmentReason(Direction only) {
        this.only = only;
    }

    public boolean allows(Direction direction) {
        return only == null || only == direction;
    }

    public boolean needsNote() {
        return this == OTHER;
    }
}