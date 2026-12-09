package np.pharmaplus.inventory.internal;

import np.pharmaplus.inventory.api.AdjustmentReason;
import np.pharmaplus.inventory.api.Direction;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.internal.StockDocumentRules.LineInput;
import np.pharmaplus.inventory.internal.StockDocumentRules.Violation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static np.pharmaplus.inventory.api.StockDocumentStatus.*;
import static np.pharmaplus.inventory.api.StockDocumentType.ADJUSTMENT;
import static np.pharmaplus.inventory.api.StockDocumentType.OPENING;
import static np.pharmaplus.inventory.internal.StockDocumentRules.*;
import static org.assertj.core.api.Assertions.assertThat;

class StockDocumentRulesTest {

    private static LineInput opening(String batchNo, String qty) {
        return new LineInput(1L, null, batchNo, null, LocalDate.of(2028, 1, 31), Direction.IN, new BigDecimal(qty), null, null);
    }

    private static LineInput adjust(long batchId, Direction d, AdjustmentReason r, String note) {
        return new LineInput(1L, batchId, null, null, null, d, BigDecimal.ONE, r, note);
    }

    @Test
    void validDocumentsHaveNoViolations() {
        assertThat(violations(OPENING, List.of(opening("B1", "10"), opening(null, "5"), opening(null, "5")))).isEmpty();
        assertThat(violations(ADJUSTMENT, List.of(adjust(7, Direction.OUT, AdjustmentReason.DAMAGED, null),
                adjust(8, Direction.IN, AdjustmentReason.COUNT_CORRECTION, null)))).isEmpty();
    }

    @Test
    void emptyAndOversizedDocuments() {
        assertThat(violations(OPENING, List.of())).containsExactly(new Violation(0, NO_LINES));
        assertThat(violations(OPENING, Collections.nCopies(MAX_LINES + 1, opening(null, "1"))))
                .contains(new Violation(0, TOO_MANY_LINES));
    }

    @Test
    void quantities() {
        assertThat(lineViolations(OPENING, opening("B1", "0"))).contains(QTY_REQUIRED);
        assertThat(lineViolations(OPENING, opening("B1", "-2"))).contains(QTY_REQUIRED);
        assertThat(lineViolations(OPENING, opening("B1", "1.0001"))).contains(QTY_INVALID);
        assertThat(lineViolations(OPENING, opening("B1", "1.5000"))).isEmpty();          // trailing zeros are fine
    }

    @Test
    void openingLinesAreInboundWithoutReasonOrBatchId() {
        var bad = new LineInput(1L, 9L, "B1", null, null, Direction.OUT, BigDecimal.ONE, AdjustmentReason.FOUND, null);
        assertThat(lineViolations(OPENING, bad))
                .contains(OPENING_MUST_BE_IN, OPENING_HAS_NO_REASON, OPENING_USES_BATCH_NO);
    }

    @Test
    void adjustmentReasonsFixTheDirection() {
        assertThat(lineViolations(ADJUSTMENT, adjust(1, Direction.IN, AdjustmentReason.DAMAGED, null)))
                .containsExactly(REASON_DIRECTION_MISMATCH);
        assertThat(lineViolations(ADJUSTMENT, adjust(1, Direction.OUT, AdjustmentReason.FOUND, null)))
                .containsExactly(REASON_DIRECTION_MISMATCH);
        assertThat(lineViolations(ADJUSTMENT, adjust(1, Direction.OUT, AdjustmentReason.OTHER, " ")))
                .containsExactly(NOTE_REQUIRED);
        assertThat(lineViolations(ADJUSTMENT, adjust(1, Direction.OUT, null, null))).containsExactly(REASON_REQUIRED);
        assertThat(lineViolations(ADJUSTMENT, new LineInput(1L, null, "B1", null, null, Direction.OUT, BigDecimal.ONE,
                AdjustmentReason.LOST, null))).contains(ADJUSTMENT_NEEDS_BATCH, ADJUSTMENT_HAS_NO_BATCH_DETAILS);
    }

    @Test
    void duplicatesAreFlaggedOnTheSecondLine() {
        assertThat(violations(OPENING, List.of(opening("b-1", "1"), opening("B-1", "2"))))
                .containsExactly(new Violation(2, DUPLICATE_LINE));
        assertThat(violations(ADJUSTMENT, List.of(adjust(5, Direction.OUT, AdjustmentReason.LOST, null),
                adjust(5, Direction.OUT, AdjustmentReason.THEFT, null))))
                .containsExactly(new Violation(2, DUPLICATE_LINE));
    }

    @Test
    void statusFlow() {
        assertThat(canMove(ADJUSTMENT, DRAFT, SUBMITTED)).isTrue();
        assertThat(canMove(ADJUSTMENT, DRAFT, POSTED)).isFalse();              // never without a second person
        assertThat(canMove(ADJUSTMENT, SUBMITTED, POSTED)).isTrue();
        assertThat(canMove(ADJUSTMENT, SUBMITTED, REJECTED)).isTrue();
        assertThat(canMove(OPENING, DRAFT, POSTED)).isTrue();
        assertThat(canMove(OPENING, DRAFT, SUBMITTED)).isFalse();
        assertThat(canMove(ADJUSTMENT, POSTED, CANCELLED)).isFalse();          // final is final
        assertThat(canMove(ADJUSTMENT, REJECTED, DRAFT)).isFalse();
    }

    @Test
    void fourEyesAndMovementTypes() {
        assertThat(isSecondPerson("ram", "sita")).isTrue();
        assertThat(isSecondPerson("ram", "RAM")).isFalse();
        assertThat(isSecondPerson(null, "sita")).isFalse();
        assertThat(movement(OPENING, Direction.IN)).isEqualTo(MovementType.OPENING);
        assertThat(movement(ADJUSTMENT, Direction.OUT)).isEqualTo(MovementType.ADJUSTMENT_OUT);
    }
}