package np.pharmaplus.identity.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** Stable error codes for the identity module. */
public enum IdentityErrors implements ErrorCode {

    /** Every login failure: wrong password, unknown user, inactive, locked. Never more specific. */
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),

    /** New password breaks a rule; details carry "violations". */
    PASSWORD_POLICY_VIOLATION(HttpStatus.UNPROCESSABLE_CONTENT),

    /** Change-password with a wrong current password (counts toward lockout). */
    CURRENT_PASSWORD_INCORRECT(HttpStatus.UNPROCESSABLE_CONTENT),

    /** Logged in, but must change the password before using the API. */
    PASSWORD_CHANGE_REQUIRED(HttpStatus.FORBIDDEN),

    // ---- user administration (ADR-017) ----
    DUPLICATE_USERNAME(HttpStatus.CONFLICT),
    GRANT_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT),
    ROLE_NOT_FOUND(HttpStatus.UNPROCESSABLE_CONTENT),
    SCOPE_NOT_FOUND(HttpStatus.UNPROCESSABLE_CONTENT),
    ROLE_EXCEEDS_YOUR_PERMISSIONS(HttpStatus.FORBIDDEN),
    DUPLICATE_GRANT(HttpStatus.CONFLICT),
    SELF_CHANGE_NOT_ALLOWED(HttpStatus.UNPROCESSABLE_CONTENT),
    LAST_ADMIN(HttpStatus.UNPROCESSABLE_CONTENT),

    /** Supervisor approval failed: wrong password, no override right here, locked, inactive (never more specific). */
    OVERRIDE_REJECTED(HttpStatus.UNPROCESSABLE_CONTENT);

    private final HttpStatus status;

    IdentityErrors(HttpStatus status) {
        this.status = status;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return name();
    }
}