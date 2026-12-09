package np.pharmaplus.catalog.internal;

import np.pharmaplus.identity.api.HttpAuthorizationRules;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

/** ADR-020 C15: the catalogue is shared, so the permission counts in ANY scope. Unknown catalogue URLs are denied. */
@Component
class CatalogAccessRules implements HttpAuthorizationRules {

    static final String READ = "catalog.read";
    static final String MANAGE = "catalog.manage";

    private static final String CATALOG = "/api/v1/catalog";
    private static final String[] MASTERS = {"units", "categories", "manufacturers", "generics", "products", "custom-fields"};

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry rules) {
        for (String master : MASTERS) {
            String base = CATALOG + "/" + master;
            rules
                .requestMatchers(HttpMethod.GET, base, base + "/*").access(anyScope(READ))
                .requestMatchers(HttpMethod.POST, base, base + "/*/activate", base + "/*/deactivate").access(anyScope(MANAGE))
                .requestMatchers(HttpMethod.PUT, base + "/*").access(anyScope(MANAGE));
        }
        rules.requestMatchers(HttpMethod.GET, CATALOG + "/barcodes/*").access(anyScope(READ));
        rules.requestMatchers(CATALOG, CATALOG + "/**").denyAll();
    }

    private static AuthorizationManager<RequestAuthorizationContext> anyScope(String permission) {
        return (authentication, context) -> {
            var auth = authentication.get();
            return new AuthorizationDecision(auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p
                    && !p.scopesFor(permission).isEmpty());
        };
    }
}