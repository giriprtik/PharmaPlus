package np.pharmaplus.shared.numbering;

import np.pharmaplus.shared.calendar.FiscalYear;
import np.pharmaplus.shared.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NumberPatternTest {

    @Test
    void rendersWithShortAndLongFiscalYear() {
        assertThat(NumberPattern.parse("SI-{FY_SHORT}-{SEQ}", 6).render(new FiscalYear(2082), 1)).isEqualTo("SI-82/83-000001");
        assertThat(NumberPattern.parse("{FY}/GRN/{SEQ}", 4).render(new FiscalYear(2082), 57)).isEqualTo("2082/83/GRN/0057");
        assertThat(NumberPattern.parse("{SEQ}-{FY_SHORT}", 3).render(new FiscalYear(2099), 999)).isEqualTo("999-99/00");
    }

    @ParameterizedTest
    @CsvSource({
            "'',                     6, BLANK",
            "SI-{FY_SHORT},          6, SEQ_COUNT",
            "{SEQ}-{SEQ}-{FY},       6, SEQ_COUNT",
            "SI-{SEQ},               6, FISCAL_YEAR_COUNT",
            "{FY}-{FY_SHORT}-{SEQ},  6, FISCAL_YEAR_COUNT",
            "SI-{FY}-{DATE}-{SEQ},   6, UNKNOWN_TOKEN",
            "si-{FY}-{SEQ},          6, INVALID_CHARACTERS",
            "SI {FY}-{SEQ},          6, INVALID_CHARACTERS",
            "SI-{FY}-{SEQ},          0, WIDTH_OUT_OF_RANGE",
            "SI-{FY}-{SEQ},         11, WIDTH_OUT_OF_RANGE",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ-0123456789-{FY}-{SEQ}, 6, TOO_LONG"})
    void rejectsBadPatterns(String pattern, int width, String reason) {
        assertThatThrownBy(() -> NumberPattern.parse(pattern, width))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(NumberingErrors.INVALID_PATTERN);
                    assertThat(e.details()).containsEntry("reason", reason);
                });
    }

    @Test
    void sequenceMustFitTheWidth() {
        NumberPattern p = NumberPattern.parse("SI-{FY}-{SEQ}", 2);
        assertThat(p.maxSequence()).isEqualTo(99);
        assertThatThrownBy(() -> p.render(new FiscalYear(2082), 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> p.render(new FiscalYear(2082), 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theLongestAllowedPatternStillFitsTheNumberColumn() {
        String longest = "ABCDEFGHIJKLMNOPQRSTUVWXYZ012-{FY}-{SEQ}";   // 40 characters
        assertThat(longest).hasSize(NumberPattern.MAX_PATTERN_LENGTH);

        NumberPattern p = NumberPattern.parse(longest, NumberPattern.MAX_WIDTH);

        assertThat(p.render(new FiscalYear(2099), p.maxSequence()))
                .hasSize(48).hasSizeLessThanOrEqualTo(NumberPattern.MAX_NUMBER_LENGTH);
    }
}