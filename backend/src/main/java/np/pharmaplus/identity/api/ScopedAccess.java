package np.pharmaplus.identity.api;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.Map;
import java.util.Optional;

/**
 * The AuthorizationManagers each module's HttpAuthorizationRules builds its URL table from (F65).
 * <ul>
 *   <li>No PharmaUserPrincipal → denied (anonymous gets 401 from the entry point).</li>
 *   <li>GLOBAL holders pass every scoped check, even for an id that doesn't exist (the service then answers 404).</li>
 *   <li>A malformed id in the path is let through: every id is a numeric @PathVariable, so Spring MVC answers 400
 *       before any controller runs. A missing path variable (a mis-wired matcher) is denied.</li>
 * </ul>
 */
public final class ScopedAccess {

    private ScopedAccess() {}

    /** What the URL points at. Empty = unknown → denied. NumberFormatException = malformed id → MVC 400. */
    @FunctionalInterface
    public interface TargetResolver {
        Optional<ScopeTarget> resolve(Map<String, String> pathVariables, OrganizationHierarchy hierarchy);
    }

    /** {companyId} / {branchId} / {locationId} exactly as in the path (organization and numbering URLs). */
    public static final TargetResolver PATH_IDS = (vars, hierarchy) -> {
        Long company = id(vars, "companyId");
        Long branch = id(vars, "branchId");
        Long location = id(vars, "locationId");
        return company == null && branch == null && location == null
                ? Optional.empty() : Optional.of(new ScopeTarget(company, branch, location));
    };

    /** Only {locationId} in the path; its branch and company come from the hierarchy (inventory URLs). */
    public static final TargetResolver LOCATION_ID = (vars, hierarchy) -> {
        Long location = id(vars, "locationId");
        return location == null ? Optional.empty() : hierarchy.targetOf(AccessScope.location(location));
    };

    /** Holds the permission in any scope; the service narrows what it shows or changes. */
    public static AuthorizationManager<RequestAuthorizationContext> anyScope(String permission) {
        return (authentication, context) -> new AuthorizationDecision(principal(authentication.get())
                .map(p -> !p.scopesFor(permission).isEmpty()).orElse(false));
    }

    /** Holds the permission at GLOBAL scope (settings, audit, the company list). */
    public static AuthorizationManager<RequestAuthorizationContext> global(String permission) {
        return (authentication, context) -> new AuthorizationDecision(principal(authentication.get())
                .map(p -> p.scopesFor(permission).contains(AccessScope.global())).orElse(false));
    }

    /** Holds the permission at a scope that covers the URL's target, in the given mode (ScopeAccess). */
    public static AuthorizationManager<RequestAuthorizationContext> covering(String permission, ScopeAccess.Mode mode,
                                                                             OrganizationHierarchy hierarchy,
                                                                             TargetResolver resolver) {
        return (authentication, context) -> {
            Optional<PharmaUserPrincipal> principal = principal(authentication.get());
            if (principal.isEmpty()) return new AuthorizationDecision(false);
            var scopes = principal.get().scopesFor(permission);
            if (scopes.contains(AccessScope.global())) return new AuthorizationDecision(true);
            Optional<ScopeTarget> target;
            try {
                target = resolver.resolve(context.getVariables(), hierarchy);
            } catch (NumberFormatException malformed) {
                return new AuthorizationDecision(true);                      // MVC answers 400
            }
            return new AuthorizationDecision(target.isPresent()
                    && ScopeAccess.covers(scopes, target.get(), mode, hierarchy));
        };
    }

    private static Optional<PharmaUserPrincipal> principal(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof PharmaUserPrincipal p
                ? Optional.of(p) : Optional.empty();
    }

    private static Long id(Map<String, String> vars, String name) {
        String value = vars.get(name);
        return value == null ? null : Long.valueOf(value);
    }
}