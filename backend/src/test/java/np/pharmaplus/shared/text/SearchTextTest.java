package np.pharmaplus.shared.text;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SearchTextTest {

    @Test
    void blankMeansNoFilter() {
        assertThat(SearchText.contains(null)).isNull();
        assertThat(SearchText.contains("   ")).isNull();
    }

    @Test
    void wildcardsAndTheEscapeCharacterMatchLiterally() {
        assertThat(SearchText.contains(" 50% ")).isEqualTo("%50!%%");
        assertThat(SearchText.contains("a_b")).isEqualTo("%a!_b%");
        assertThat(SearchText.contains("[x]")).isEqualTo("%![x]%");
        assertThat(SearchText.contains("hi!")).isEqualTo("%hi!!%");     // escape first, or "!%" would be read wrong
    }

    @Test
    void longInputIsCut() {
        assertThat(SearchText.contains("x".repeat(500))).hasSize(SearchText.MAX_LENGTH + 2);
    }
}