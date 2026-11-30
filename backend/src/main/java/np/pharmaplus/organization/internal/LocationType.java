package np.pharmaplus.organization.internal;

/**
 * Where stock can sit. MUST match ck_location_type in V002__organization.sql:
 * adding a value here without a migration (or vice versa) fails on insert.
 */
public enum LocationType {

    WAREHOUSE,
    RETAIL_STORE,
    MAIN_STORE,
    OPD,
    IPD_WARD,
    ER,
    OT,
    QUARANTINE,
    DISPOSAL,
    IN_TRANSIT;

    /** Same rule as ck_location_no_sale_from_blocked. */
    public boolean canAllowSale() {
        return this != QUARANTINE && this != DISPOSAL && this != IN_TRANSIT;
    }
}