package np.pharmaplus.procurement.internal;

import np.pharmaplus.identity.api.HttpAuthorizationRules;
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

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry rules) {
        rules
            .requestMatchers(HttpMethod.GET, SUPPLIERS, SUPPLIERS + "/*").access(ScopedAccess.anyScope(READ))
            .requestMatchers(HttpMethod.POST, SUPPLIERS, SUPPLIERS + "/*/activate", SUPPLIERS + "/*/deactivate")
                .access(ScopedAccess.anyScope(SUPPLIER_MANAGE))
            .requestMatchers(HttpMethod.PUT, SUPPLIERS + "/*").access(ScopedAccess.anyScope(SUPPLIER_MANAGE))
            .requestMatchers(PROCUREMENT, PROCUREMENT + "/**").denyAll();     // closed until a rule exists
    }
}