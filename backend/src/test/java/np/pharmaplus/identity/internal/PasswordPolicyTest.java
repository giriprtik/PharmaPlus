package np.pharmaplus.identity.internal;

import np.pharmaplus.shared.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static np.pharmaplus.identity.internal.PasswordPolicy.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {

    private final PasswordEncoder encoder = new PasswordConfig().passwordEncoder();
    private final PasswordPolicy policy = new PasswordPolicy(new PasswordPolicyProperties(10), encoder);

    @Test
    void acceptsAGoodPassword() {
        assertThat(policy.violations("Kathmandu-Valley-7", "ram.sharma", null)).isEmpty();
    }

    @Test
    void rejectsShortPasswords() {
        assertThat(policy.violations("Short-1", "ram.sharma", null)).containsExactly(TOO_SHORT);
    }

    @Test
    void minimumCountsCharacters_notBytes() {
        assertThat(policy.violations("क".repeat(10), "ram.sharma", null)).isEmpty();          // 10 chars, 30 bytes
    }

    @Test
    void maximumCountsUtf8Bytes() {
        assertThat(policy.violations("क".repeat(25), "ram.sharma", null)).containsExactly(TOO_LONG);   // 25 chars, 75 bytes
    }

    @Test
    void rejectsPasswordsContainingTheUsername_ignoringCase() {
        assertThat(policy.violations("RAM.SHARMA-2026!", "ram.sharma", null)).containsExactly(CONTAINS_USERNAME);
    }

    @Test
    void shortUsernamesOnlyBlockAnExactMatch() {
        assertThat(policy.violations("Programming-2026", "ram", null)).isEmpty();
    }

    @Test
    void rejectsTheCurrentPassword() {
        String currentHash = encoder.encode("Kathmandu-Valley-7");
        assertThat(policy.violations("Kathmandu-Valley-7", "ram.sharma", currentHash)).containsExactly(SAME_AS_CURRENT);
    }

    @Test
    void checkThrowsWithTheRulesBroken() {
        assertThatThrownBy(() -> policy.check("short", "ram.sharma", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("password rules");
    }
}