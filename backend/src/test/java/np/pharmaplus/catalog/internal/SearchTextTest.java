package np.pharmaplus.catalog.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SearchTextTest {

    @Test
    void blankMeansNoFilter_andTextIsTrimmed() {
        assertThat(SearchText.contains(null)).isNull();
        assertThat(SearchText.contains("   ")).isNull();
        assertThat(SearchText.contains("  para ")).isEqualTo("%para%");
        assertThat(SearchText.contains("x".repeat(500))).hasSize(SearchText.MAX_LENGTH + 2);
    }

    @Test
    void sqlServerWildcardsAndTheEscapeCharacterAreEscaped() {
        assertThat(SearchText.contains("50%_[a]!")).isEqualTo("%50!%!_![a]!!%");
    }
}