package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.HttpAuthorizationRules;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.core.annotation.Order;
import java.time.Clock;

/**
 * The security rules for every HTTP request.
 *
 *  - Deny by default: everything needs a logged-in session except the listed public paths.
 *    WHO may do WHAT: each module's HttpAuthorizationRules (permissions + scopes), ending in denyAll() for its prefix.
 *  - Sessions: server-side in SQL Server (ADR-011). Cookie flags and idle timeout: application.yml.
 *    Absolute timeout: AbsoluteSessionTimeoutFilter.
 *  - CSRF: cookie-to-header for the SPA. The browser JS reads XSRF-TOKEN and sends X-XSRF-TOKEN on writes.
 *  - Errors: problem JSON via ProblemSecurityHandlers -> GlobalExceptionHandler
 *    (UNAUTHENTICATED, ACCESS_DENIED, CSRF_TOKEN_INVALID, PASSWORD_CHANGE_REQUIRED).
 */
@Configuration
@EnableConfigurationProperties(SessionPolicyProperties.class)
class SecurityConfig {

    /**
     * OpenAPI JSON + Swagger UI (only exist when springdoc is enabled: local/dev).
     * Own chain: public, no session, and a CSP that lets Swagger UI load its own scripts/styles.
     * Checked BEFORE the main chain (@Order(1)); the main chain keeps default-src 'none' for the API.
     */
    @Bean
    @Order(1)
    SecurityFilterChain apiDocsSecurity(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(cache -> cache.requestCache(new NullRequestCache()))
            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives(
                    "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'"))
                .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)));
        return http.build();
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, SessionPolicyProperties policy, Clock clock,
                                    SecurityContextRepository securityContextRepository,
                                    ProblemSecurityHandlers problems,
                                    ObjectProvider<HttpAuthorizationRules> moduleRules) throws Exception {
        http
            .authorizeHttpRequests(auth -> {
                auth
                    .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                    .requestMatchers("/error").permitAll()          // so real errors aren't masked as 403
                    .requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll();
                moduleRules.orderedStream().forEach(rules -> rules.configure(auth));   // each module's URLs
                auth.anyRequest().authenticated();                                     // e.g. /api/v1/auth/me
            })

            .securityContext(context -> context.securityContextRepository(securityContextRepository))

            .csrf(csrf -> csrf.spa())

            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                .sessionFixation(fixation -> fixation.changeSessionId()))

            // Default would save every rejected request in a NEW session = a DB row per anonymous 401.
            .requestCache(cache -> cache.requestCache(new NullRequestCache()))

            // No HTML login page, no basic auth, no default /logout. JSON login/logout: AuthController.
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)

            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(problems)       // 401 UNAUTHENTICATED
                .accessDeniedHandler(problems))           // 403 ACCESS_DENIED / CSRF_TOKEN_INVALID

            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))

            .addFilterAfter(new AbsoluteSessionTimeoutFilter(policy.sessionMaxAge(), clock),
                            SecurityContextHolderFilter.class)
            .addFilterAfter(new PasswordChangeRequiredFilter(problems), AuthorizationFilter.class);

        return http.build();
    }
}