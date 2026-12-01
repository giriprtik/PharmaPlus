package np.pharmaplus.identity.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

/**
 * How passwords are hashed  (~ ASP.NET Core Identity's IPasswordHasher).
 *
 * DelegatingPasswordEncoder writes the algorithm into every hash: "{bcrypt}$2a$12$...".
 * So we can switch to a stronger algorithm later (e.g. {argon2}) and old hashes still verify;
 * each user is upgraded when they next log in. That's why AppUser requires hashes to start with "{".
 */
@Configuration
class PasswordConfig {

    /**
     * bcrypt cost factor: each +1 doubles the work. 12 takes roughly a quarter of a second per check
     * on a typical server: unnoticeable for one login, very expensive for someone guessing millions.
     */
    static final int BCRYPT_STRENGTH = 12;

    @Bean
    PasswordEncoder passwordEncoder() {
        String defaultId = "bcrypt";
        Map<String, PasswordEncoder> encoders = Map.of(defaultId, new BCryptPasswordEncoder(BCRYPT_STRENGTH));
        return new DelegatingPasswordEncoder(defaultId, encoders);
    }
}