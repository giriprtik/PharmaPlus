package np.pharmaplus.identity.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * ⚠️ TEMPORARY (Step 4, File 1): allows every request, exactly like before security was added.
 *
 * Adding spring-boot-starter-security locks everything by default. While Step 4 is built
 * file by file, this keeps the app and tests working. It is NOT a security configuration:
 * gap G1 stays open until File 5 replaces this class.
 *
 * Do not deploy. Do not copy.
 */
@Configuration
class SecurityConfig {

    @Bean
    SecurityFilterChain temporaryAllowAll(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())   // TEMPORARY: File 5 denies by default
            .csrf(csrf -> csrf.disable());                                   // TEMPORARY: File 5 enables CSRF for the React app
        return http.build();
    }
}