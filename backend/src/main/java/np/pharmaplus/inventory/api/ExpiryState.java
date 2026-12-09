package np.pharmaplus.inventory.api;

/** Derived from expiry date, today (Nepal) and the near-expiry setting. NONE = product doesn't track expiry. */
public enum ExpiryState { OK, NEAR_EXPIRY, EXPIRED, NONE }