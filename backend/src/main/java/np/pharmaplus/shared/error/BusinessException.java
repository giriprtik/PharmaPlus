package np.pharmaplus.shared.error;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Throw this from services when a business rule says no.
 * GlobalExceptionHandler (File 10) turns it into an RFC 7807 problem response:
 *
 *   HTTP 422
 *   { "title": "Unprocessable Content", "status": 422,
 *     "detail": "Credit limit exceeded", "code": "BUSINESS_RULE_VIOLATION",
 *     "limit": "50000.00" }
 *
 * Unchecked (RuntimeException) on purpose, like every .NET exception:
 * callers don't have to declare it, and it rolls back @Transactional methods.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Map<String, Object> details;

    public BusinessException(ErrorCode errorCode, String message) {
        this(errorCode, message, Map.of());
    }

    public BusinessException(ErrorCode errorCode, String message, Map<String, ?> details) {
        super(message);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
        this.details = Collections.unmodifiableMap(new LinkedHashMap<>(details));
    }

    public static BusinessException notFound(String entity, Object id) {
        return new BusinessException(CommonErrors.NOT_FOUND,
                entity + " " + id + " was not found",
                Map.of("entity", entity, "id", String.valueOf(id)));
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    /** Extra fields added to the problem response (must be safe to show the user). */
    public Map<String, Object> details() {
        return details;
    }
}