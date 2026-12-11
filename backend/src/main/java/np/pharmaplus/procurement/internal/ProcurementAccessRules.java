package np.pharmaplus.procurement.internal;

import np.pharmaplus.identity.api.HttpAuthorizationRules;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.ScopeAccess.Mode;
import np.pharmaplus.identity.api.ScopedAccess;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/** ADR-022 P1/P8. Suppliers are shared: the permission counts in any scope. Unknown procurement URLs are denied. */
@Component
class ProcurementAccessRules implements HttpAuthorizationRules {

    static final String READ = "procurement.read";
    static final String SUPPLIER_MANAGE = "procurement.supplier.manage";

    private static final String PROCUREMENT = "/api/v1/procurement";
    private static final String SUPPLIERS = PROCUREMENT + "/suppliers";
    static final String ORDER_MANAGE = "procurement.order.manage";
    private static final String ORDERS = PROCUREMENT + "/locations/{locationId}/orders";
    static final String RECEIVE = "procurement.receive";
    private static final String RECEIPTS = PROCUREMENT + "/locations/{locationId}/receipts";
    static final String RETURN_MANAGE = "procurement.return";
    private static final String SUPPLIER_RETURNS = PROCUREMENT + "/locations/{locationId}/supplier-returns";

    private final OrganizationHierarchy hierarchy;

    ProcurementAccessRules(OrganizationHierarchy hierarchy) {
        this.hierarchy = hierarchy;
    }

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry rules) {
        rules
            .requestMatchers(HttpMethod.GET, SUPPLIERS, SUPPLIERS + "/*").access(ScopedAccess.anyScope(READ))
            .requestMatchers(HttpMethod.POST, SUPPLIERS, SUPPLIERS + "/*/activate", SUPPLIERS + "/*/deactivate")
                .access(ScopedAccess.anyScope(SUPPLIER_MANAGE))
            .requestMatchers(HttpMethod.PUT, SUPPLIERS + "/*").access(ScopedAccess.anyScope(SUPPLIER_MANAGE))
            .requestMatchers(HttpMethod.GET, ORDERS, ORDERS + "/{orderId}")
                .access(ScopedAccess.covering(READ, Mode.READ, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.POST, ORDERS, ORDERS + "/{orderId}/*")
                .access(ScopedAccess.covering(ORDER_MANAGE, Mode.MANAGE, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.PUT, ORDERS + "/{orderId}")
                .access(ScopedAccess.covering(ORDER_MANAGE, Mode.MANAGE, hierarchy, ScopedAccess.LOCATION_ID))
                .requestMatchers(HttpMethod.GET, RECEIPTS, RECEIPTS + "/{receiptId}")
                .access(ScopedAccess.covering(READ, Mode.READ, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.POST, RECEIPTS, RECEIPTS + "/{receiptId}/*")
                .access(ScopedAccess.covering(RECEIVE, Mode.MANAGE, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.PUT, RECEIPTS + "/{receiptId}")
                .access(ScopedAccess.covering(RECEIVE, Mode.MANAGE, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.GET, RECEIPTS + "/{receiptId}/returnable")
                .access(ScopedAccess.covering(RETURN_MANAGE, Mode.MANAGE, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.GET, SUPPLIER_RETURNS, SUPPLIER_RETURNS + "/{returnId}")
                .access(ScopedAccess.covering(READ, Mode.READ, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.POST, SUPPLIER_RETURNS, SUPPLIER_RETURNS + "/{returnId}/*")
                .access(ScopedAccess.covering(RETURN_MANAGE, Mode.MANAGE, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(HttpMethod.PUT, SUPPLIER_RETURNS + "/{returnId}")
                .access(ScopedAccess.covering(RETURN_MANAGE, Mode.MANAGE, hierarchy, ScopedAccess.LOCATION_ID))
            .requestMatchers(PROCUREMENT, PROCUREMENT + "/**").denyAll();     // closed until a rule exists
    }
}