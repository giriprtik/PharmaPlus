package np.pharmaplus.identity.api;

/**
 * Field limits for the identity module: the ONE place these numbers are written.
 * Must match V004__identity.sql. Used by entities, DTOs and the schema guard test.
 */
public final class IdentityLimits {

    private IdentityLimits() { }

    /** Usernames: lower case a-z 0-9 . _ -  (ck_app_user_username). */
    public static final int USERNAME_MIN = 3;
    public static final int USERNAME_MAX = 50;
    public static final int DISPLAY_NAME_MAX = 100;
    public static final int EMAIL_MAX = 254;
    /** Room for any DelegatingPasswordEncoder format ({bcrypt}..., {argon2}...). */
    public static final int PASSWORD_HASH_MAX = 255;
    /** Upper bound on a password typed at login (stops huge payloads). The real policy (72 bytes UTF-8) is File 7. */
    public static final int PASSWORD_INPUT_MAX = 128;

    public static final int ROLE_CODE_MAX = 20;
    public static final int ROLE_NAME_MAX = 100;
    public static final int PERMISSION_CODE_MAX = 100;
    public static final int PERMISSION_DESCRIPTION_MAX = 200;

    /** Who revoked a grant: same size as the audit columns. */
    public static final int REVOKED_BY_MAX = 100;

    /** bcrypt only reads the first 72 BYTES. A Nepali letter is 3 bytes in UTF-8. */
    public static final int PASSWORD_MAX_BYTES = 72;
}