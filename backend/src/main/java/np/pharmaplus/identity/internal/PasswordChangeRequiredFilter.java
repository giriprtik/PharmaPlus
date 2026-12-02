package np.pharmaplus.identity.internal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import np.pharmaplus.identity.api.IdentityErrors;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.shared.error.BusinessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * While a user must change their password, only these calls are allowed. Everything else: 403 PASSWORD_CHANGE_REQUIRED.
 * NOT a @Component (same reason as AbsoluteSessionTimeoutFilter).
 */
final class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    static final String MESSAGE = "You must change your password before continuing.";

    private static final Set<String> ALLOWED = Set.of(
            "GET /api/v1/auth/me",
            "GET /api/v1/auth/csrf",
            "POST /api/v1/auth/password",
            "POST /api/v1/auth/logout");

    private final ProblemSecurityHandlers problems;

    PasswordChangeRequiredFilter(ProblemSecurityHandlers problems) {
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal principal
                && principal.isMustChangePassword()
                && !ALLOWED.contains(request.getMethod() + " " + pathOf(request))) {
            problems.resolve(request, response,
                    new BusinessException(IdentityErrors.PASSWORD_CHANGE_REQUIRED, MESSAGE),
                    HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        chain.doFilter(request, response);
    }

    private static String pathOf(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }
}