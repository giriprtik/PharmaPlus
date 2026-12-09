package np.pharmaplus.inventory.internal;

import np.pharmaplus.catalog.api.ProductKind;
import np.pharmaplus.inventory.internal.BatchRules.BatchInput;
import np.pharmaplus.inventory.internal.BatchRules.ProductFacts;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static np.pharmaplus.inventory.internal.BatchRules.*;
import static org.assertj.core.api.Assertions.assertThat;

class BatchRulesTest {

    private static final ProductFacts MEDICINE = new ProductFacts(ProductKind.MEDICINE, true);
    private static final ProductFacts BANDAGE = new ProductFacts(ProductKind.MEDICAL_SUPPLY, false);
    private static final LocalDate EXP = LocalDate.of(2027, 6, 30);

    @Test
    void aMedicineNeedsTheSuppliersBatchNumberAndExpiry() {
        assertThat(violations(MEDICINE, new BatchInput("AB12", null, EXP), false, null)).isEmpty();
        assertThat(violations(MEDICINE, new BatchInput(" ", null, null), false, null))
                .containsExactly(BATCH_NO_REQUIRED, EXPIRY_REQUIRED);
    }

    @Test
    void otherKindsMayHaveNoBatchNumber_andNoExpiryWhenNotTracked() {
        assertThat(violations(BANDAGE, new BatchInput(null, null, null), false, null)).isEmpty();
        assertThat(violations(BANDAGE, new BatchInput(null, null, EXP), false, null)).containsExactly(EXPIRY_NOT_TRACKED);
        assertThat(needsSupplierBatchNo(ProductKind.MEDICAL_SUPPLY)).isFalse();
    }

    @Test
    void batchNumbersAreNormalisedAndChecked() {
        assertThat(normalizeBatchNo(" ab 12/c.1 ")).isEqualTo("AB12/C.1");
        assertThat(violations(MEDICINE, new BatchInput("AB#1", null, EXP), false, null)).containsExactly(BATCH_NO_INVALID);
        assertThat(violations(MEDICINE, new BatchInput("---", null, EXP), false, null)).containsExactly(BATCH_NO_INVALID);
        assertThat(violations(MEDICINE, new BatchInput("X".repeat(31), null, EXP), false, null)).containsExactly(BATCH_NO_INVALID);
    }

    @Test
    void datesInOrder_andTheSameBatchKeepsItsExpiry() {
        assertThat(violations(MEDICINE, new BatchInput("AB12", EXP, EXP), false, null)).containsExactly(DATES_OUT_OF_ORDER);
        assertThat(violations(MEDICINE, new BatchInput("AB12", null, EXP), true, EXP)).isEmpty();
        assertThat(violations(MEDICINE, new BatchInput("AB12", null, EXP), true, EXP.minusMonths(1)))
                .containsExactly(EXPIRY_MISMATCH);
    }

    @Test
    void typedAutoNumberIsReservedForNewBatchesOnly() {
        var product = new ProductFacts(ProductKind.MEDICINE, true);
        var expiry = LocalDate.of(2028, 1, 31);
        var input = new BatchInput("AUTO-20261209-7", null, expiry);

        assertThat(BatchRules.violations(product, input, false, null)).contains(BatchRules.BATCH_NO_RESERVED);   // new batch
        assertThat(BatchRules.violations(product, input, true, expiry)).isEmpty();                               // topping up an existing one
    }
}