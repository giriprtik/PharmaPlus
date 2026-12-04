package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.CustomFieldType;
import np.pharmaplus.catalog.internal.CustomFieldRules.Definition;
import np.pharmaplus.shared.error.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static np.pharmaplus.catalog.api.CustomFieldType.*;
import static np.pharmaplus.catalog.internal.CustomFieldRules.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CustomFieldRulesTest {

    private static final Definition STORAGE = new Definition(1, "STORAGE", SELECT, List.of("Room temperature", "Cold chain"), false);
    private static final Definition MAX_DISCOUNT = new Definition(2, "MAX_DISCOUNT", NUMBER, List.of(), false);
    private static final Definition IMPORTED = new Definition(3, "IMPORTED", BOOLEAN, List.of(), false);
    private static final Definition LAUNCHED = new Definition(4, "LAUNCHED", DATE, List.of(), false);
    private static final Definition NOTE = new Definition(5, "NOTE", TEXT, List.of(), true);
    private static final List<Definition> ALL = List.of(STORAGE, MAX_DISCOUNT, IMPORTED, LAUNCHED, NOTE);

    @Test
    void valuesAreStoredCanonically() {
        Result r = check(ALL, Map.of("storage", "cold CHAIN", "max_discount", "12.50", "IMPORTED", "TRUE",
                "LAUNCHED", "2026-12-04", "NOTE", "  keep dry "));

        assertThat(r.errors()).isEmpty();
        assertThat(r.values()).containsEntry(1L, "Cold chain").containsEntry(2L, "12.5").containsEntry(3L, "true")
                .containsEntry(4L, "2026-12-04").containsEntry(5L, "keep dry");
        assertThat(canonical(MAX_DISCOUNT, "0.000")).isEqualTo("0");
        assertThat(canonical(MAX_DISCOUNT, "1E+2")).isEqualTo("100");
    }

    @Test
    void everyProblemIsReportedPerField() {
        Result r = check(ALL, Map.of("STORAGE", "Frozen", "MAX_DISCOUNT", "abc", "IMPORTED", "yes",
                "LAUNCHED", "04/12/2026", "NOPE", "1"));

        assertThat(r.errors()).containsEntry("STORAGE", NOT_AN_OPTION).containsEntry("MAX_DISCOUNT", NOT_A_NUMBER)
                .containsEntry("IMPORTED", NOT_A_BOOLEAN).containsEntry("LAUNCHED", NOT_A_DATE)
                .containsEntry("NOPE", UNKNOWN_FIELD).containsEntry("NOTE", REQUIRED);
    }

    @Test
    void blankMeansNoValue_hugeOrOverPreciseNumbersAreRejected() {
        assertThat(check(ALL, Map.of("NOTE", "x", "STORAGE", "  ")).values()).doesNotContainKey(1L);
        assertThat(check(ALL, Map.of("NOTE", "x", "MAX_DISCOUNT", "1e100000000")).errors())
                .containsEntry("MAX_DISCOUNT", NOT_A_NUMBER);                       // never expanded
        assertThat(check(ALL, Map.of("NOTE", "x", "MAX_DISCOUNT", "0.0000001")).errors())
                .containsEntry("MAX_DISCOUNT", NOT_A_NUMBER);
        assertThat(check(ALL, Map.of("NOTE", "x".repeat(501))).errors()).containsEntry("NOTE", TOO_LONG);
    }

    @Test
    void definitionOptionRules() {
        assertThat(options(SELECT, List.of(" A ", "B"))).containsExactly("A", "B");
        assertReason(() -> options(TEXT, List.of("A")), "OPTIONS_NOT_ALLOWED");
        assertReason(() -> options(SELECT, List.of()), "OPTIONS_REQUIRED");
        assertReason(() -> options(SELECT, List.of("A", "a")), "DUPLICATE_OPTION");
        assertReason(() -> options(SELECT, List.of("A\nB")), "OPTION_INVALID");
        assertReason(() -> checkNoOptionRemoved(List.of("A", "B"), List.of("B", "C")), "OPTION_REMOVED");
        checkNoOptionRemoved(List.of("A", "B"), List.of("B", "A", "C"));              // reorder + add: fine
    }

    private static void assertReason(Runnable call, String reason) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.errorCode()).isEqualTo(CatalogErrors.CUSTOM_FIELD_DEFINITION_INVALID);
            assertThat(e.details()).containsEntry("reason", reason);
        });
    }
}