package np.pharmaplus.identity.internal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * While a user must change their password, only these calls are allowed. Everything else: 403 PASSWORD_CHANGE_REQUIRED.
 * NOT a @Component (same reason as AbsoluteSessionTimeoutFilter). File 9 moves the JSON body to the shared problem writer.
 */
final class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    private static final Set<String> ALLOWED = Set.of(
            "GET /api/v1/auth/me",
            "GET /api/v1/auth/csrf",
            "POST /api/v1/auth/password",
            "POST /api/v1/auth/logout");

    static final String BODY = """
            {"type":"about:blank","title":"Forbidden","status":403,\
            "detail":"You must change your password before continuing.","code":"PASSWORD_CHANGE_REQUIRED"}""";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal principal
                && principal.isMustChangePassword()
                && !ALLOWED.contains(request.getMethod() + " " + pathOf(request))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write(BODY);
            return;
        }
        chain.doFilter(request, response);
    }

    private static String pathOf(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }
}