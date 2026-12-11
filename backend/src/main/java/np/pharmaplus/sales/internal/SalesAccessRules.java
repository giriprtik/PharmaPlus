package np.pharmaplus.sales.internal;

import np.pharmaplus.identity.api.HttpAuthorizationRules;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.ScopeAccess.Mode;
import np.pharmaplus.identity.api.ScopedAccess;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/** ADR-023 S10. Everything is per selling location; unknown sales URLs are denied. */
@Component
class SalesAccessRules implements HttpAuthorizationRules {

    static final String SELL = "sales.sell";
    static final String READ = "sales.read";
    static final String RETURN = "sales.return";

    private static final String SALES = "/api/v1/sales";
    private static final String LOCATION = SALES + "/locations/{locationId}";
    private static final String INVOICES = LOCATION + "/invoices";

    private final OrganizationHierarchy hierarchy;

    SalesAccessRules(OrganizationHierarchy hierarchy) {
        this.hierarchy = hierarchy;
    }

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry rules) {
        rules
            // selling
            .requestMatchers(HttpMethod.POST, LOCATION + "/quote", INVOICES)
                .access(ScopedAccess.covering(SELL, Mode.MANAGE, hierarchy, ScopedAccess.LOCATION_ID))
            // returns (ADR-024): the more specific invoice URL first, before the plain invoice reads below
            .requestMatchers(HttpMethod.GET, INVOICES + "/{invoiceId}/returnable")
                .access(ScopedAccess.covering(RETURN, Mode.MANAGE, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.POST, LOCATION + "/returns/quote", LOCATION + "/returns")
                .access(ScopedAccess.covering(RETURN, Mode.MANAGE, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.POST, LOCATION + "/returns/{returnId}/print")
                .access(ScopedAccess.covering(READ, Mode.READ, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.GET, LOCATION + "/returns/{returnId}")
                .access(ScopedAccess.covering(READ, Mode.READ, hierarchy, ScopedAccess.LOCATION_ID))
            // reading and printing invoices
            .requestMatchers(HttpMethod.GET, INVOICES, INVOICES + "/{invoiceId}")
                .access(ScopedAccess.covering(READ, Mode.READ, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.POST, INVOICES + "/{invoiceId}/print")
                .access(ScopedAccess.covering(READ, Mode.READ, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(SALES, SALES + "/**").denyAll();       // closed until a rule exists
    }
}