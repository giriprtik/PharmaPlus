package np.pharmaplus.shared.persistence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JpaAuditingConfigTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void noOneLoggedInIsSystem() {
        assertThat(JpaAuditingConfig.currentAuditor()).isEqualTo("system");
    }

    @Test
    void anonymousIsSystem() {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertThat(JpaAuditingConfig.currentAuditor()).isEqualTo("system");
    }

    @Test
    void loggedInUserIsTheirUsername() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("ram.sharma", null, List.of()));
        assertThat(JpaAuditingConfig.currentAuditor()).isEqualTo("ram.sharma");
    }
}