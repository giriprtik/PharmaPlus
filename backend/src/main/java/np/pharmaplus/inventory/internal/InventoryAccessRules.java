package np.pharmaplus.inventory.internal;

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
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Stock belongs to a location (ADR-021 S12): the permission must cover THAT location, via its company, branch or the
 * location itself (ScopeAccess). Unknown /inventory URLs are denied.
 */
@Component
class InventoryAccessRules implements HttpAuthorizationRules {

    static final String READ = "inventory.read";
    static final String ADJUST = "inventory.adjust";

    private static final String INVENTORY = "/api/v1/inventory";
    private static final String LOCATION = INVENTORY + "/locations/{locationId}";
    private static final String PRODUCT = LOCATION + "/products/{productId}";
    private static final String DOCUMENTS = LOCATION + "/documents";

    private final OrganizationHierarchy hierarchy;

    InventoryAccessRules(OrganizationHierarchy hierarchy) {
        this.hierarchy = hierarchy;
    }

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry rules) {
        rules
            .requestMatchers(HttpMethod.GET, LOCATION + "/stock", LOCATION + "/near-expiry",
                    PRODUCT + "/batches", PRODUCT + "/card", PRODUCT + "/fefo").access(atLocation(READ, Mode.READ))
            .requestMatchers(HttpMethod.GET, DOCUMENTS, DOCUMENTS + "/{documentId}").access(atLocation(READ, Mode.READ))
            .requestMatchers(HttpMethod.POST, DOCUMENTS, DOCUMENTS + "/{documentId}/*").access(atLocation(ADJUST, Mode.MANAGE))
            .requestMatchers(HttpMethod.PUT, DOCUMENTS + "/{documentId}").access(atLocation(ADJUST, Mode.MANAGE))
            .requestMatchers(HttpMethod.GET, INVENTORY + "/locations").access(anyScope(READ))
            .requestMatchers(INVENTORY, INVENTORY + "/**").denyAll();       // closed until a rule exists
    }

        /** The permission must cover the location in the path (via its company, branch or itself), in the given mode. */
    private AuthorizationManager<RequestAuthorizationContext> atLocation(String permission, Mode mode) {
        return ScopedAccess.covering(permission, mode, hierarchy, ScopedAccess.LOCATION_ID);
    }

    private static AuthorizationManager<RequestAuthorizationContext> anyScope(String permission) {
        return ScopedAccess.anyScope(permission);
    }
}