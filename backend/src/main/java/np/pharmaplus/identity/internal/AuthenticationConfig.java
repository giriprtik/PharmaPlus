package np.pharmaplus.identity.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import java.util.List;


/** The pieces the login endpoint uses. SecurityConfig uses the same SecurityContextRepository. */
@Configuration
@EnableConfigurationProperties({LoginPolicyProperties.class, PasswordPolicyProperties.class,
        BootstrapAdminProperties.class})
class AuthenticationConfig {

    /**
     * Username + password -> PharmaUserPrincipal.
     * Account status (inactive, locked) is checked AFTER the password, not before:
     * a wrong password always costs one bcrypt check, so response time doesn't reveal the account's status.
     */
    @Bean
    AuthenticationManager authenticationManager(IdentityUserDetailsService users, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        provider.setPreAuthenticationChecks(user -> { });
        provider.setPostAuthenticationChecks(new AccountStatusUserDetailsChecker());
        return new ProviderManager(provider);   // erases the hash from the principal after success
    }

    /** Where a logged-in security context lives between requests: the (Spring Session) HTTP session. */
    @Bean
    SecurityContextRepository securityContextRepository() {
        return new DelegatingSecurityContextRepository(
                new RequestAttributeSecurityContextRepository(), new HttpSessionSecurityContextRepository());
    }

    /**
     * Must behave exactly like the repository csrf.spa() uses: cookie XSRF-TOKEN, readable by JS.
     * Used to rotate the token at login and clear it at logout.
     */
    @Bean
    CsrfTokenRepository csrfCookieRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    /** Applied at login: new session ID (fixation protection) and a new CSRF token. */
    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy(CsrfTokenRepository csrfCookieRepository) {
        return new CompositeSessionAuthenticationStrategy(List.of(
                new ChangeSessionIdAuthenticationStrategy(),
                new CsrfAuthenticationStrategy(csrfCookieRepository)));
    }
}