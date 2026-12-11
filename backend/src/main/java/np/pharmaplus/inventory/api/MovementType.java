package np.pharmaplus.inventory.api;

/** ck_stock_ledger_type: never rename. Sales, purchases and returns add their own types in later steps (S9). */
public enum MovementType {
    OPENING(true), RECEIPT(true), TRANSFER_IN(true), ADJUSTMENT_IN(true), CUSTOMER_RETURN(true),
    ISSUE(false), TRANSFER_OUT(false), ADJUSTMENT_OUT(false), SUPPLIER_RETURN(false);

    private final boolean inbound;

    MovementType(boolean inbound) { this.inbound = inbound; }

    /** Stock comes in (qty_in) or goes out (qty_out); ck_stock_ledger_direction enforces the same. */
    public boolean isInbound() { return inbound; }
}