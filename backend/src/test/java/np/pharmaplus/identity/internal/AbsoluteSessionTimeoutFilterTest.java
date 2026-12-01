package np.pharmaplus.identity.internal;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static np.pharmaplus.identity.internal.AbsoluteSessionTimeoutFilter.AUTHENTICATED_AT;
import static org.assertj.core.api.Assertions.assertThat;

class AbsoluteSessionTimeoutFilterTest {

    private static final Instant NOW = Instant.parse("2026-12-01T06:00:00Z");
    private static final Duration DAY = Duration.ofHours(24);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void expiredSessionIsInvalidated_andUserLoggedOut() throws Exception {
        MockHttpSession session = sessionLoggedInAt(NOW.minus(DAY));
        authenticate();

        run(new AbsoluteSessionTimeoutFilter(DAY, clock), session);

        assertThat(session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void sessionWithinMaxAgeIsKept() throws Exception {
        MockHttpSession session = sessionLoggedInAt(NOW.minus(DAY).plusSeconds(1));
        authenticate();

        run(new AbsoluteSessionTimeoutFilter(DAY, clock), session);

        assertThat(session.isInvalid()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void firstAuthenticatedRequestStampsTheSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        authenticate();

        run(new AbsoluteSessionTimeoutFilter(DAY, clock), session);

        assertThat(session.getAttribute(AUTHENTICATED_AT)).isEqualTo(NOW);
    }

    @Test
    void anonymousRequestNeverCreatesASession() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();

        new AbsoluteSessionTimeoutFilter(DAY, clock).doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void zeroMaxAgeMeansUnlimited() throws Exception {
        MockHttpSession session = sessionLoggedInAt(NOW.minus(Duration.ofDays(1000)));
        authenticate();

        run(new AbsoluteSessionTimeoutFilter(Duration.ZERO, clock), session);

        assertThat(session.isInvalid()).isFalse();
    }

    private static MockHttpSession sessionLoggedInAt(Instant at) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AUTHENTICATED_AT, at);
        return session;
    }

    private static void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("ram", null, List.of()));
    }

    private static void run(AbsoluteSessionTimeoutFilter filter, MockHttpSession session) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(session);
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    }
}