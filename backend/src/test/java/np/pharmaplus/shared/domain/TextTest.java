package np.pharmaplus.shared.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TextTest {

    private static final List<String> VALID_CODES = List.of("AB", "KTM-01", "A_B-9", "A".repeat(20));
    private static final List<String> INVALID_CODES = List.of("A", "KTM 01", "KTM.01", "काठमाडौं", "A".repeat(21), "");

    @Test
    void codeIsTrimmedAndUpperCased() {
        assertThat(Text.code("  ktm-01 ", "code")).isEqualTo("KTM-01");
    }

    @Test
    void codeAcceptsValidValuesIncludingBoundaries() {
        VALID_CODES.forEach(c -> assertThat(Text.code(c, "code")).isEqualTo(c));
    }

    @Test
    void codeRejectsInvalidValues() {
        INVALID_CODES.forEach(c ->
                assertThatThrownBy(() -> Text.code(c, "code")).as(c).isInstanceOf(IllegalArgumentException.class));
        assertThatThrownBy(() -> Text.code(null, "code")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void upperCasingIgnoresTheServerLocale() {
        // In Turkish, "i".toUpperCase() is "İ" (dotted). Text.code() must still give "KI".
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertThat(Text.code("ki", "code")).isEqualTo("KI");
        } finally {
            Locale.setDefault(previous);   // never leak a changed default into other tests
        }
    }

    @Test
    void dtoInputRegexAgreesWithCode() {
        Pattern input = Pattern.compile(Text.CODE_INPUT_REGEX);
        VALID_CODES.forEach(c -> assertThat(input.matcher(c).matches()).as(c).isTrue());
        assertThat(input.matcher("  ktm-01 ").matches()).isTrue();          // lower case + spaces accepted at the edge
        INVALID_CODES.forEach(c -> assertThat(input.matcher(c).matches()).as(c).isFalse());
    }

    @Test
    void requiredAndOptionalText() {
        assertThat(Text.required("  Pharmacy ", "name", 10)).isEqualTo("Pharmacy");
        assertThatThrownBy(() -> Text.required("   ", "name", 10)).hasMessageContaining("required");
        assertThatThrownBy(() -> Text.required("Too long name", "name", 5)).hasMessageContaining("at most 5");

        assertThat(Text.optional("   ", "address", 10)).isNull();          // blank becomes null
        assertThat(Text.optional(null, "address", 10)).isNull();
        assertThat(Text.optional(" Thamel ", "address", 10)).isEqualTo("Thamel");
    }

    @Test
    void digitsMustBeExactlyN() {
        assertThat(Text.digits(" 601234567 ", "pan", 9)).isEqualTo("601234567");
        assertThatThrownBy(() -> Text.digits("12345678", "pan", 9)).hasMessageContaining("exactly 9 digits");
        assertThatThrownBy(() -> Text.digits("60123456A", "pan", 9)).hasMessageContaining("exactly 9 digits");
    }
}