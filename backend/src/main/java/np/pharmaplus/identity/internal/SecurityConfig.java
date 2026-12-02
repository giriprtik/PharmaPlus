package np.pharmaplus.identity.internal;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

import java.time.Clock;

/**
 * The security rules for every HTTP request.
 *
 *  - Deny by default: everything needs a logged-in session except the listed public paths.
 *    WHO may do WHAT is checked per endpoint with permissions (File 10).
 *  - Sessions: server-side in SQL Server (ADR-011). Cookie flags and idle timeout: application.yml.
 *    Absolute timeout: AbsoluteSessionTimeoutFilter.
 *  - CSRF: cookie-to-header for the SPA. The browser JS reads XSRF-TOKEN and sends X-XSRF-TOKEN on writes.
 *  - Errors: 401 when not logged in, 403 when not allowed. Problem JSON bodies come in File 8.
 */
@Configuration
@EnableConfigurationProperties(SessionPolicyProperties.class)
class SecurityConfig {

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, SessionPolicyProperties policy, Clock clock,
                                    SecurityContextRepository securityContextRepository) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers("/error").permitAll()          // so real errors aren't masked as 403
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                .anyRequest().authenticated())

            .securityContext(context -> context.securityContextRepository(securityContextRepository))

            .csrf(csrf -> csrf.spa())

            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                .sessionFixation(fixation -> fixation.changeSessionId()))

            // Default would save every rejected request in a NEW session = a DB row per anonymous 401.
            .requestCache(cache -> cache.requestCache(new NullRequestCache()))

            // No HTML login page, no basic auth, no default /logout. JSON login/logout come in File 6.
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)

            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))

            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))

            .addFilterAfter(new AbsoluteSessionTimeoutFilter(policy.sessionMaxAge(), clock),
                            SecurityContextHolderFilter.class)
            .addFilterAfter(new PasswordChangeRequiredFilter(), AuthorizationFilter.class);

        return http.build();
    }
}