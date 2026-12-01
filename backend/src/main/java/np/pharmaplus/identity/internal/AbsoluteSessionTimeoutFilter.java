package np.pharmaplus.identity.internal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Ends a session a fixed time after login, even if the user stays active.
 * Spring Session only has an IDLE timeout; this adds the ABSOLUTE one.
 *
 * The login time is stored as a session attribute. File 6 stamps it at login; this filter also stamps any
 * authenticated session that lacks it, so the rule holds whatever created the session.
 *
 * NOT a @Component: Spring Boot would also register it as a plain servlet filter, outside the
 * security chain, and it would run twice. SecurityConfig adds it to the chain explicitly.
 */
final class AbsoluteSessionTimeoutFilter extends OncePerRequestFilter {

    static final String AUTHENTICATED_AT = "pp.authenticatedAt";

    private final Duration maxAge;   // ZERO = unlimited
    private final Clock clock;

    AbsoluteSessionTimeoutFilter(Duration maxAge, Clock clock) {
        this.maxAge = maxAge;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);          // never CREATE a session here
        if (session != null) {
            Instant now = clock.instant();
            if (session.getAttribute(AUTHENTICATED_AT) instanceof Instant since) {
                if (!maxAge.isZero() && !now.isBefore(since.plus(maxAge))) {
                    session.invalidate();                          // deletes the row; browser cookie is expired
                    SecurityContextHolder.clearContext();          // this request continues as anonymous -> 401
                }
            } else if (isAuthenticated()) {
                session.setAttribute(AUTHENTICATED_AT, now);       // stamped even when unlimited, so a limit set later works
            }
        }
        chain.doFilter(request, response);
    }

    private static boolean isAuthenticated() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken);
    }
}