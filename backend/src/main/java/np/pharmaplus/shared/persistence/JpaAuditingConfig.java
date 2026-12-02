package np.pharmaplus.shared.persistence;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.util.Optional;

/**
 * Fills BaseEntity's created_at/by and updated_at/by on every JPA save.
 *
 * "by" = the logged-in user's username, or "system" when no one is logged in (startup, jobs, bootstrap).
 * Uses only Spring Security's Authentication.getName(), so the shared kernel doesn't depend on the identity module.
 * Native/JDBC updates bypass this: they must set updated_by themselves (see AppUserRepository).
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorAware", dateTimeProviderRef = "auditingDateTimeProvider")
class JpaAuditingConfig {

    static final String SYSTEM = "system";

    @Bean
    AuditorAware<String> auditorAware() {
        return () -> Optional.of(currentAuditor());
    }

    /** Same clock as the rest of the app (millisecond ticks, matches DATETIME2(3)). */
    @Bean
    DateTimeProvider auditingDateTimeProvider(Clock clock) {
        return () -> Optional.of(clock.instant());
    }

    static String currentAuditor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return SYSTEM;
        }
        return auth.getName();       // = PharmaUserPrincipal.getUsername(), at most 50 chars
    }
}