package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.HttpAuthorizationRules;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

/**
 * URL rules for user administration. The permission is checked here (any scope);
 * WHICH users/scopes an admin may touch is decided in UserAdminService (ADR-017).
 */
@Component
class IdentityAccessRules implements HttpAuthorizationRules {

    private static final String USERS = "/api/v1/users";

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry rules) {
        rules
            .requestMatchers(HttpMethod.GET, USERS, USERS + "/{userId}").access(anyScope(UserAdminService.USER_READ))
            .requestMatchers(HttpMethod.POST, USERS, USERS + "/{userId}/grants", USERS + "/{userId}/grants/{grantId}/revoke",
                             USERS + "/{userId}/reset-password", USERS + "/{userId}/unlock",
                             USERS + "/{userId}/deactivate", USERS + "/{userId}/activate")
                .access(anyScope(UserAdminService.USER_MANAGE))
            .requestMatchers(HttpMethod.PUT, USERS + "/{userId}").access(anyScope(UserAdminService.USER_MANAGE))
            .requestMatchers(USERS, USERS + "/**").denyAll()              // closed until a rule exists

            // Any logged-in user may ASK; OverrideService checks location + the supervisor's rights.
            .requestMatchers(HttpMethod.POST, "/api/v1/overrides").authenticated()
            .requestMatchers("/api/v1/overrides", "/api/v1/overrides/**").denyAll();
    }

    private static AuthorizationManager<RequestAuthorizationContext> anyScope(String permission) {
        return (authentication, context) -> new AuthorizationDecision(
                authentication.get() != null
                        && authentication.get().getPrincipal() instanceof PharmaUserPrincipal p
                        && p.hasPermission(permission));
    }
}