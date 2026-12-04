package np.pharmaplus.platform.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.HttpAuthorizationRules;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.ScopeAccess;
import np.pharmaplus.identity.api.ScopeTarget;

/** Settings are global, so managing them needs the permission at GLOBAL scope. Unknown /settings URLs are denied. */
@Component
class PlatformAccessRules implements HttpAuthorizationRules {

    static final String SETTINGS_MANAGE = "platform.settings.manage";

    private static final String SETTINGS = "/api/v1/settings";
    static final String AUDIT_READ = "platform.audit.read";
    private static final String AUDIT = "/api/v1/audit";
    private static final String CALENDAR = "/api/v1/calendar";

    static final String NUMBERING_MANAGE = "platform.numbering.manage";
    private static final String NUMBERING = "/api/v1/numbering";
    private static final String SERIES = NUMBERING + "/companies/{companyId}/series";

    private final OrganizationHierarchy hierarchy;

    PlatformAccessRules(OrganizationHierarchy hierarchy) {
        this.hierarchy = hierarchy;
    }

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry rules) {
        rules
            .requestMatchers(HttpMethod.GET, SETTINGS + "/client").authenticated()
            .requestMatchers(HttpMethod.GET, SETTINGS).access(global(SETTINGS_MANAGE))
            .requestMatchers(HttpMethod.PUT, SETTINGS + "/*").access(global(SETTINGS_MANAGE))
            .requestMatchers(HttpMethod.POST, SETTINGS + "/*/reset").access(global(SETTINGS_MANAGE))
            .requestMatchers(HttpMethod.GET, AUDIT).access(global(AUDIT_READ))
            .requestMatchers(HttpMethod.GET, CALENDAR + "/today", CALENDAR + "/to-bs", CALENDAR + "/to-ad",
            CALENDAR + "/years/*/months").authenticated()
            .requestMatchers(HttpMethod.GET, CALENDAR + "/readiness", CALENDAR + "/years").access(global(SETTINGS_MANAGE))
            .requestMatchers(HttpMethod.POST, CALENDAR + "/years/*/confirm").access(global(SETTINGS_MANAGE))
            .requestMatchers(HttpMethod.GET, SERIES, SERIES + "/{seriesId}").access(company(NUMBERING_MANAGE))
            .requestMatchers(HttpMethod.POST, SERIES).access(company(NUMBERING_MANAGE))
            .requestMatchers(HttpMethod.PUT, SERIES + "/{seriesId}").access(company(NUMBERING_MANAGE))
            .requestMatchers(NUMBERING, NUMBERING + "/**").denyAll()
            .requestMatchers(CALENDAR, CALENDAR + "/**").denyAll()
            .requestMatchers(AUDIT, AUDIT + "/**").denyAll()
            .requestMatchers(SETTINGS, SETTINGS + "/**").denyAll();
    }

    private static AuthorizationManager<RequestAuthorizationContext> global(String permission) {
        return (authentication, context) -> {
            var auth = authentication.get();
            return new AuthorizationDecision(auth != null && auth.getPrincipal() instanceof PharmaUserPrincipal p
                    && p.scopesFor(permission).contains(AccessScope.global()));
        };
    }

    /** The permission must cover the company in the URL (MANAGE mode), like OrganizationAccessRules. */
    private AuthorizationManager<RequestAuthorizationContext> company(String permission) {
        return (authentication, context) -> {
            var auth = authentication.get();
            if (auth == null || !(auth.getPrincipal() instanceof PharmaUserPrincipal p)) {
                return new AuthorizationDecision(false);
            }
            long companyId;
            try {
                companyId = Long.parseLong(context.getVariables().get("companyId"));
            } catch (NumberFormatException notANumber) {
                return new AuthorizationDecision(true);         // MVC answers 400 for a non-numeric id
            }
            return new AuthorizationDecision(ScopeAccess.covers(p.scopesFor(permission),
                    new ScopeTarget(companyId, null, null), ScopeAccess.Mode.MANAGE, hierarchy));
        };
    }
}