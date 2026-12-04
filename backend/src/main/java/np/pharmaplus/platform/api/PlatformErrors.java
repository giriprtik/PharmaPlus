package np.pharmaplus.platform.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** Stable error codes for the platform module. */
public enum PlatformErrors implements ErrorCode {

    /** No such setting key. */
    UNKNOWN_SETTING(HttpStatus.NOT_FOUND),

    /** Value not a number, too precise, or outside min/max; details: setting, reason, min, max. */
    INVALID_SETTING_VALUE(HttpStatus.UNPROCESSABLE_CONTENT);

    private final HttpStatus status;

    PlatformErrors(HttpStatus status) {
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