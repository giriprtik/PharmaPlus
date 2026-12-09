package np.pharmaplus.organization.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.HttpAuthorizationRules;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.api.ScopeAccess;
import np.pharmaplus.identity.api.ScopeAccess.Mode;
import np.pharmaplus.identity.api.ScopeTarget;
import np.pharmaplus.identity.api.ScopedAccess;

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

        private static AuthorizationManager<RequestAuthorizationContext> global(String permission) {
        return ScopedAccess.global(permission);
    }

    /** The permission must cover the company/branch/location in the URL; parent-scoped lookups 404 mismatches. */
    private AuthorizationManager<RequestAuthorizationContext> scoped(String permission, Mode mode) {
        return ScopedAccess.covering(permission, mode, hierarchy, ScopedAccess.PATH_IDS);
    }
}