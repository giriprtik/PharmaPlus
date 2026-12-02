package np.pharmaplus.shared.error;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
/**
 * One place that turns exceptions into RFC 7807 "problem" JSON
 * (~ app.UseExceptionHandler + ProblemDetails in ASP.NET Core).
 *
 * Every error response has a stable "code" field. Internal details
 * (stack traces, SQL, class names) are logged, never sent to the client.
 *
 * Extending ResponseEntityExceptionHandler gives standard handling for
 * Spring MVC's own exceptions (bad JSON, wrong HTTP method, unknown URL ...).
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Standard problem fields: BusinessException details may never overwrite these. */
    private static final Set<String> RESERVED_KEYS = Set.of("type", "title", "status", "detail", "instance", "code", "errors");

    // ---- Security (Step 4, File 9) ----------------------------------------------------------
    // Reached from Spring Security's filters via ProblemSecurityHandlers, and from controllers.
    // Without these, an AccessDeniedException would hit the catch-all → 500.

    private static final Logger SECURITY_LOG = LoggerFactory.getLogger("np.pharmaplus.security");

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> handleUnauthenticated(AuthenticationException ex) {
        return securityProblem(CommonErrors.UNAUTHENTICATED, "Please log in to continue.");
    }

    @ExceptionHandler(CsrfException.class)
    ResponseEntity<ProblemDetail> handleCsrf(CsrfException ex, HttpServletRequest request) {
        SECURITY_LOG.warn("CSRF token missing or invalid: {} {}", request.getMethod(), request.getRequestURI());
        return securityProblem(CommonErrors.CSRF_TOKEN_INVALID,
                "Your security token is missing or expired. Refresh the page and try again.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        SECURITY_LOG.warn("Access denied: {} {} for {}", request.getMethod(), request.getRequestURI(),
                auth == null ? "anonymous" : auth.getName());
        return securityProblem(CommonErrors.ACCESS_DENIED, "You do not have permission to do this.");
    }

    private static ResponseEntity<ProblemDetail> securityProblem(CommonErrors code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.status(), detail);
        problem.setProperty("code", code.name());
        return ResponseEntity.status(code.status()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    @ExceptionHandler(BusinessException.class)
    public ProblemDetail handleBusiness(BusinessException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(ex.errorCode().status(), ex.getMessage());
        ex.details().forEach((key, value) -> {
            if (!RESERVED_KEYS.contains(key)) {
                pd.setProperty(key, value);
            }
        });
        pd.setProperty("code", ex.errorCode().code());   // set last: a detail can never overwrite it
        log.info("Business rule rejected request: {} - {}", ex.errorCode().code(), ex.getMessage());
        return pd;
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(
                CommonErrors.CONCURRENT_MODIFICATION.status(),
                "This record was changed by someone else. Reload it and try again.");
        pd.setProperty("code", CommonErrors.CONCURRENT_MODIFICATION.code());
        return pd;
    }

     /**
     * A database constraint rejected the write. Only unique-key violations (two users saving the
     * same code at the same moment) are a normal 409. Anything else (CHECK, FK, NOT NULL) means
     * invalid data got past validation: a bug, so it's treated as a 500.
     * Constraint names and values are logged, never sent to the client.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        Integer sqlError = sqlErrorCode(ex);
        boolean duplicateKey = sqlError != null && (sqlError == 2627 || sqlError == 2601);   // SQL Server: unique constraint / unique index
        if (!duplicateKey) {
            return handleUnexpected(ex);
        }
        log.warn("Duplicate key rejected: {}", ex.getMostSpecificCause().getMessage());
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(CommonErrors.CONFLICT.status(),
                "This conflicts with existing data, for example a code that is already in use. Reload and try again.");
        pd.setProperty("code", CommonErrors.CONFLICT.code());
        return pd;
    }

    private static Integer sqlErrorCode(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql) {
                return sql.getErrorCode();
            }
        }
        return null;
    }

    /** @Valid failed on a request body: return every bad field at once. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> Map.of(
                        "field", fe.getField(),
                        "message", Objects.requireNonNullElse(fe.getDefaultMessage(), "is invalid")))
                .toList();

        ProblemDetail pd = ex.getBody();
        pd.setDetail("One or more fields are invalid.");
        pd.setProperty("code", CommonErrors.VALIDATION_FAILED.code());
        pd.setProperty("errors", errors);
        return handleExceptionInternal(ex, pd, headers, status, request);
    }

    /**
     * Every problem response Spring MVC builds itself (bad URL, wrong method, unreadable JSON,
     * type mismatch ...) passes through here. Give each one a stable "code" like ours, and don't
     * reveal framework wording such as "No static resource ...".
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {

        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail pd) {
            if (pd.getProperties() == null || !pd.getProperties().containsKey("code")) {
                pd.setProperty("code", codeFor(statusCode));
            }
            if (ex instanceof NoResourceFoundException) {
                pd.setDetail("The requested resource was not found.");
            }
        }
        return response;
    }

    private static String codeFor(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "BAD_REQUEST";
            case 404 -> "NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 406 -> "NOT_ACCEPTABLE";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            default -> "HTTP_" + status.value();
        };
    }

    /** Last resort: log everything, tell the client nothing internal. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(
                CommonErrors.INTERNAL_ERROR.status(),
                "Something went wrong. Please try again or contact support.");
        pd.setProperty("code", CommonErrors.INTERNAL_ERROR.code());
        return pd;
    }
}