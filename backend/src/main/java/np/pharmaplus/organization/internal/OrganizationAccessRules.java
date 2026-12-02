package np.pharmaplus.organization.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.HttpAuthorizationRules;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.api.ScopeAccess;
import np.pharmaplus.identity.api.ScopeAccess.Mode;
import np.pharmaplus.identity.api.ScopeTarget;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Who may call which organization endpoint. The path variables give the target; the services' parent-scoped
 * lookups then 404 any URL whose IDs don't belong together. Unknown /api/v1/companies URLs are denied.
 */
@Component
class OrganizationAccessRules implements HttpAuthorizationRules {

    static final String READ = "organization.read";
    static final String COMPANY_MANAGE = "organization.company.manage";
    static final String BRANCH_MANAGE = "organization.branch.manage";
    static final String LOCATION_MANAGE = "organization.location.manage";

    private static final String COMPANIES = "/api/v1/companies";
    private static final String COMPANY = COMPANIES + "/{companyId}";
    private static final String BRANCH = COMPANY + "/branches/{branchId}";
    private static final String LOCATION = BRANCH + "/locations/{locationId}";

    private final OrganizationHierarchy hierarchy;

    OrganizationAccessRules(OrganizationHierarchy hierarchy) {
        this.hierarchy = hierarchy;
    }

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry rules) {
        rules
            .requestMatchers(HttpMethod.GET, COMPANIES).access(global(READ))
            .requestMatchers(HttpMethod.POST, COMPANIES).access(global(COMPANY_MANAGE))

            .requestMatchers(HttpMethod.GET, COMPANY, COMPANY + "/branches").access(scoped(READ, Mode.READ))
            .requestMatchers(HttpMethod.PUT, COMPANY).access(scoped(COMPANY_MANAGE, Mode.MANAGE))
            .requestMatchers(HttpMethod.POST, COMPANY + "/branches").access(scoped(BRANCH_MANAGE, Mode.MANAGE))

            .requestMatchers(HttpMethod.GET, BRANCH, BRANCH + "/locations").access(scoped(READ, Mode.READ))
            .requestMatchers(HttpMethod.PUT, BRANCH).access(scoped(BRANCH_MANAGE, Mode.MANAGE))
            .requestMatchers(HttpMethod.POST, BRANCH + "/locations").access(scoped(LOCATION_MANAGE, Mode.MANAGE))

            .requestMatchers(HttpMethod.GET, LOCATION).access(scoped(READ, Mode.READ))
            .requestMatchers(HttpMethod.PUT, LOCATION).access(scoped(LOCATION_MANAGE, Mode.MANAGE))

            .requestMatchers(COMPANIES, COMPANIES + "/**").denyAll();       // closed until a rule exists
    }

    /** The permission must be held at GLOBAL scope. */
    private static AuthorizationManager<RequestAuthorizationContext> global(String permission) {
        return (authentication, context) -> new AuthorizationDecision(
                principalOf(authentication.get()) instanceof PharmaUserPrincipal p
                        && p.scopesFor(permission).contains(AccessScope.global()));
    }

    /** The permission must be held at a scope that covers the company/branch/location in the URL. */
    private AuthorizationManager<RequestAuthorizationContext> scoped(String permission, Mode mode) {
        return (authentication, context) -> {
            if (!(principalOf(authentication.get()) instanceof PharmaUserPrincipal p)) {
                return new AuthorizationDecision(false);
            }
            ScopeTarget target;
            try {
                target = targetOf(context.getVariables());
            } catch (NumberFormatException notANumber) {
                // A malformed ID is a bad request, not a permission question. Every organization ID is a Long
                // @PathVariable, so Spring MVC rejects it with 400 before any controller code runs.
                return new AuthorizationDecision(true);
            }
            return new AuthorizationDecision(ScopeAccess.covers(p.scopesFor(permission), target, mode, hierarchy));
        };
    }

    private static Object principalOf(Authentication authentication) {
        return authentication == null ? null : authentication.getPrincipal();
    }

    /** @throws NumberFormatException if an ID in the URL isn't a number */
    static ScopeTarget targetOf(Map<String, String> variables) {
        return new ScopeTarget(id(variables, "companyId"), id(variables, "branchId"), id(variables, "locationId"));
    }

    private static Long id(Map<String, String> variables, String name) {
        String value = variables.get(name);
        return value == null ? null : Long.valueOf(value);
    }
}