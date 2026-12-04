package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.ControlledClass;
import np.pharmaplus.catalog.api.ProductKind;
import np.pharmaplus.catalog.api.VatCategory;
import np.pharmaplus.catalog.internal.ProductChangeRules.Stored;
import np.pharmaplus.catalog.internal.ProductChangeRules.StoredPack;
import np.pharmaplus.catalog.internal.ProductSpec.PackSpec;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static np.pharmaplus.catalog.internal.ProductChangeRules.*;
import static org.assertj.core.api.Assertions.assertThat;

class ProductChangeRulesTest {

    private static final Stored STORED = new Stored("CET-500", 1L, List.of(
            new StoredPack(10L, new BigDecimal("1.0000"), true),
            new StoredPack(11L, new BigDecimal("10.0000"), false)));

    @Test
    void anUnchangedProductPasses_scaleAndCaseDoNotMatter() {
        assertThat(violations(STORED, " cet-500", spec(1L, pack(10L, "1", true), pack(11L, "10", false)))).isEmpty();
        assertThat(violations(STORED, null, spec(1L, pack(10L, "1", true), pack(11L, "10", false)))).isEmpty();
    }

    @Test
    void codeAndBaseUnitAreFixed() {
        assertThat(violations(STORED, "OTHER", spec(2L, pack(10L, "1", true), pack(11L, "10", false))))
                .containsExactly(CODE_IMMUTABLE, BASE_UNIT_IMMUTABLE);
    }

    @Test
    void packsCanBeAddedButNotDroppedRescaledOrRebased() {
        assertThat(violations(STORED, null, spec(1L, pack(10L, "1", true)))).containsExactly(PACK_MISSING);
        assertThat(violations(STORED, null, spec(1L, pack(10L, "1", true), pack(11L, "20", false))))
                .containsExactly(PACK_QTY_IMMUTABLE);
        assertThat(violations(STORED, null, spec(1L, pack(10L, "1", false), pack(11L, "10", true))))
                .containsExactly(BASE_PACK_CHANGED);
        assertThat(violations(STORED, null, spec(1L, pack(10L, "1", true), pack(11L, "10", false), pack(null, "100", true))))
                .containsExactly(BASE_PACK_CHANGED);
        assertThat(violations(STORED, null, spec(1L, pack(10L, "1", true), pack(11L, "10", false), pack(null, "100", false))))
                .isEmpty();
    }

    @Test
    void foreignOrRepeatedPackIdsAreRejected_andNewProductsCarryNoIds() {
        assertThat(violations(STORED, null, spec(1L, pack(10L, "1", true), pack(11L, "10", false), pack(99L, "5", false))))
                .containsExactly(UNKNOWN_PACK);
        assertThat(violations(STORED, null, spec(1L, pack(10L, "1", true), pack(11L, "10", false), pack(11L, "10", false))))
                .containsExactly(UNKNOWN_PACK);
        assertThat(forNew(spec(1L, pack(10L, "1", true)))).containsExactly(UNKNOWN_PACK);
    }

    private static PackSpec pack(Long id, String qty, boolean base) {
        return new PackSpec(id, "P" + qty, new BigDecimal(qty), base, true, true, false, false, true, List.of());
    }

    private static ProductSpec spec(Long baseUnitId, PackSpec... packs) {
        return new ProductSpec("CET-500", "Cetamol", null, ProductKind.MEDICINE, null, null, null, null, baseUnitId,
                VatCategory.EXEMPT, false, ControlledClass.NONE, true, null, null, List.of(), List.of(packs));
    }
}