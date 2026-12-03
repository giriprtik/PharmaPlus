package np.pharmaplus.shared.audit;

/** Every auditable action. The name is stored (≤ 60 chars); never rename one after release. */
public enum AuditAction {
    // sign-in (identity)
    LOGIN_SUCCEEDED, LOGIN_FAILED, ACCOUNT_LOCKED, LOGOUT, PASSWORD_CHANGED,
    // user administration (identity, ADR-017)
    USER_CREATED, USER_PROFILE_UPDATED, USER_PASSWORD_RESET, USER_UNLOCKED,
    USER_DEACTIVATED, USER_ACTIVATED, ROLE_GRANTED, ROLE_REVOKED,
    // supervisor override (ADR-016)
    OVERRIDE_APPROVED, OVERRIDE_REJECTED, OVERRIDE_USED,
    // organization
    COMPANY_CREATED, COMPANY_UPDATED, BRANCH_CREATED, BRANCH_UPDATED, LOCATION_CREATED, LOCATION_UPDATED,
    // platform
    SETTING_CHANGED, SETTING_RESET, CALENDAR_YEAR_CONFIRMED, DOC_SERIES_CREATED, DOC_SERIES_UPDATED
}