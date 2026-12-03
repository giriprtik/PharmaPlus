package np.pharmaplus.identity.api;

/** Actions that need a supervisor's approval at the counter (ADR-016 D2). Must match ck_override_approval_action. */
public enum OverrideAction {
    VOID_BILL,
    DISCOUNT_ABOVE_LIMIT,
    PRICE_CHANGE,
    RETURN,
    BELOW_COST_SALE,
    REPRINT_ORIGINAL
}