package np.pharmaplus.organization.api;

/**
 * Field limits for the organization module: the ONE place these numbers are written.
 *
 * Used by entities (@Column length), DTOs (@Size), and checked against the real
 * database columns by the schema guard test. All three must agree, so they all read from here.
 * Values must match V002__organization.sql.
 */
public final class OrganizationLimits {

    private OrganizationLimits() { }   // constants only

    /** Codes: also enforced by Text.code() and the ck_*_code constraints (2-20, A-Z 0-9 _ -). */
    public static final int CODE_MIN = 2;
    public static final int CODE_MAX = 20;

    public static final int COMPANY_NAME_MAX = 200;
    public static final int PAN_LENGTH = 9;
    public static final int EMAIL_MAX = 254;     // RFC 5321 maximum address length

    public static final int BRANCH_NAME_MAX = 200;
    public static final int LOCATION_NAME_MAX = 100;
    public static final int LOCATION_TYPE_MAX = 30;

    public static final int LICENSE_MAX = 50;
    public static final int ADDRESS_MAX = 300;
    public static final int PHONE_MAX = 20;
}