package np.pharmaplus.identity.api;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The shared URL checks (F65); each module's scope-matrix integration tests cover them end to end. */
class ScopedAccessTest {

    private static final String P = "x.read";
    private final OrganizationHierarchy hierarchy = mock(OrganizationHierarchy.class);

    private static Authentication user(Map<String, Set<AccessScope>> permissions) {
        var principal = new PharmaUserPrincipal(1L, "u", "U", null, true, false, false, permissions);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of());
    }

    private static boolean allowed(AuthorizationManager<RequestAuthorizationContext> rule, Authentication auth,
                                   Map<String, String> vars) {
        var result = rule.authorize(() -> auth, new RequestAuthorizationContext(new MockHttpServletRequest(), vars));
        return result != null && result.isGranted();
    }

    @Test
    void anyScopeAndGlobal() {
        var company = user(Map.of(P, Set.of(AccessScope.company(5L))));
        var global = user(Map.of(P, Set.of(AccessScope.global())));
        var nobody = user(Map.of());

        assertThat(allowed(ScopedAccess.anyScope(P), company, Map.of())).isTrue();
        assertThat(allowed(ScopedAccess.anyScope(P), nobody, Map.of())).isFalse();
        assertThat(allowed(ScopedAccess.anyScope(P), null, Map.of())).isFalse();
        assertThat(allowed(ScopedAccess.global(P), company, Map.of())).isFalse();
        assertThat(allowed(ScopedAccess.global(P), global, Map.of())).isTrue();
    }

    @Test
    void pathIdsMustBeCovered_malformedGoesToMvc_missingIsDenied() {
        var rule = ScopedAccess.covering(P, ScopeAccess.Mode.READ, hierarchy, ScopedAccess.PATH_IDS);
        var company5 = user(Map.of(P, Set.of(AccessScope.company(5L))));

        assertThat(allowed(rule, company5, Map.of("companyId", "5"))).isTrue();
        assertThat(allowed(rule, company5, Map.of("companyId", "6"))).isFalse();
        assertThat(allowed(rule, company5, Map.of("companyId", "abc"))).isTrue();     // MVC answers 400
        assertThat(allowed(rule, company5, Map.of())).isFalse();                       // matcher without an id
        assertThat(allowed(rule, null, Map.of("companyId", "5"))).isFalse();
    }

    @Test
    void locationIsLookedUp_unknownIsDeniedExceptForGlobal() {
        when(hierarchy.targetOf(any())).thenReturn(Optional.empty());
        when(hierarchy.targetOf(AccessScope.location(11L))).thenReturn(Optional.of(new ScopeTarget(5L, 2L, 11L)));
        var rule = ScopedAccess.covering(P, ScopeAccess.Mode.READ, hierarchy, ScopedAccess.LOCATION_ID);
        var company5 = user(Map.of(P, Set.of(AccessScope.company(5L))));
        var global = user(Map.of(P, Set.of(AccessScope.global())));

        assertThat(allowed(rule, company5, Map.of("locationId", "11"))).isTrue();
        assertThat(allowed(rule, company5, Map.of("locationId", "99"))).isFalse();
        assertThat(allowed(rule, global, Map.of("locationId", "99"))).isTrue();
    }
}