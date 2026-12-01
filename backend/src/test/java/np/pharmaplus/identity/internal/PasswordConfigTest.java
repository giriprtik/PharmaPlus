package np.pharmaplus.identity.internal;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordConfigTest {

    private final PasswordEncoder encoder = new PasswordConfig().passwordEncoder();

    @Test
    void hashesAreBcryptCost12WithAlgorithmPrefix() {
        assertThat(encoder.encode("Correct-Horse-1")).startsWith("{bcrypt}$2a$12$");
    }

    @Test
    void correctPasswordMatches_wrongDoesNot() {
        String hash = encoder.encode("Correct-Horse-1");
        assertThat(encoder.matches("Correct-Horse-1", hash)).isTrue();
        assertThat(encoder.matches("correct-horse-1", hash)).isFalse();
    }

    @Test
    void samePasswordGivesDifferentHashes_saltedEachTime() {
        assertThat(encoder.encode("Same-Password-1")).isNotEqualTo(encoder.encode("Same-Password-1"));
    }

    @Test
    void appUserAcceptsEncoderOutputButRejectsRawPasswords() {
        new AppUser("ram.sharma", "Ram Sharma", encoder.encode("Correct-Horse-1"));   // fine
        assertThatThrownBy(() -> new AppUser("ram.sharma", "Ram Sharma", "Correct-Horse-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("never a raw password");
    }
}