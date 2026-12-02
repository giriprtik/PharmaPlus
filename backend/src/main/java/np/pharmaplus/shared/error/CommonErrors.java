package np.pharmaplus.shared.error;

import org.springframework.http.HttpStatus;

/** Error codes every module can use. Module-specific codes live in each module. */
public enum CommonErrors implements ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    NOT_FOUND(HttpStatus.NOT_FOUND),

    /** The request is well-formed but breaks a business rule (e.g. credit limit exceeded). */
    BUSINESS_RULE_VIOLATION(HttpStatus.UNPROCESSABLE_CONTENT),   // 422 (renamed from UNPROCESSABLE_ENTITY in Spring 7 / RFC 9110)
    CONFLICT(HttpStatus.CONFLICT),

    /** Someone else saved the record first (optimistic lock). Reload and retry. */
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT),
    
    /** Not logged in, or the session ended. */
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),

    /** Logged in, but this permission or scope isn't granted. */
    ACCESS_DENIED(HttpStatus.FORBIDDEN),

    /** Write request without a valid CSRF token. */
    CSRF_TOKEN_INVALID(HttpStatus.FORBIDDEN),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    CommonErrors(HttpStatus status) {
        this.status = status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }
}