package np.pharmaplus.identity.api;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

/**
 * A module's URL rules. Each module that exposes endpoints provides one bean; SecurityConfig applies them all.
 * Every module MUST end its rules with denyAll() for its own URL prefix, so a new endpoint is closed until it has a rule.
 */
public interface HttpAuthorizationRules {

    void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry rules);
}