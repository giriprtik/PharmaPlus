package np.pharmaplus.identity.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** Stable error codes for the identity module. */
public enum IdentityErrors implements ErrorCode {

    /** Every login failure: wrong password, unknown user, inactive, locked. Never more specific. */
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED);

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