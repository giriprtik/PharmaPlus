package np.pharmaplus.identity.internal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;

/**
 * Bridge from Spring Security's filters to GlobalExceptionHandler, so 401/403 responses are the same
 * problem JSON (with "code") as every other error. Also used by PasswordChangeRequiredFilter.
 */
@Component
class ProblemSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final HandlerExceptionResolver resolver;

    // Qualifier needed: Spring Boot has more than one HandlerExceptionResolver bean.
    ProblemSecurityHandlers(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        resolve(request, response, ex, HttpServletResponse.SC_UNAUTHORIZED);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
            throws IOException {
        resolve(request, response, ex, HttpServletResponse.SC_FORBIDDEN);
    }

    /** Writes the problem JSON via @RestControllerAdvice; if nothing handles it, at least the right status. */
    void resolve(HttpServletRequest request, HttpServletResponse response, Exception ex, int fallbackStatus)
            throws IOException {
        if (resolver.resolveException(request, response, null, ex) == null) {
            response.sendError(fallbackStatus);
        }
    }
}