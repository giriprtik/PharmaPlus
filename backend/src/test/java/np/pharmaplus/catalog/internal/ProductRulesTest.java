package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.ControlledClass;
import np.pharmaplus.catalog.api.DosageForm;
import np.pharmaplus.catalog.api.ProductKind;
import np.pharmaplus.catalog.api.StrengthUnit;
import np.pharmaplus.catalog.api.VatCategory;
import np.pharmaplus.catalog.internal.ProductSpec.IngredientSpec;
import np.pharmaplus.catalog.internal.ProductSpec.PackSpec;
import np.pharmaplus.shared.error.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static np.pharmaplus.catalog.internal.ProductRules.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductRulesTest {

    private static final PackSpec TABLET = pack("Tablet", "1", true, true, false);
    private static final PackSpec STRIP = new PackSpec(null, "Strip", new BigDecimal("10"), false, true, true, false, true, true, List.of("8901234567890"));

    @Test
    void aWellFormedMedicinePasses() {
        assertThat(violations(medicine(List.of(TABLET, STRIP)))).isEmpty();
    }

    @Test
    void aBandageNeedsNoCompositionOrDosageForm() {
        ProductSpec bandage = spec(ProductKind.MEDICAL_SUPPLY, null, false, ControlledClass.NONE, List.of(),
                List.of(new PackSpec(null, "Piece", BigDecimal.ONE, true, true, true, true, true, true, List.of())));
        assertThat(violations(bandage)).isEmpty();
    }

    @Test
    void kindDecidesWhatIsAllowed() {
        assertThat(violations(spec(ProductKind.MEDICINE, DosageForm.TABLET, false, ControlledClass.NONE, List.of(), List.of(TABLET, STRIP))))
                .contains(COMPOSITION_REQUIRED);
        assertThat(violations(spec(ProductKind.PERSONAL_CARE, DosageForm.TABLET, true, ControlledClass.NONE,
                List.of(new IngredientSpec(1L, null, null)), List.of(TABLET, STRIP))))
                .contains(COMPOSITION_NOT_ALLOWED, DOSAGE_FORM_NOT_ALLOWED, MEDICINE_ONLY_FLAG);
    }

    @Test
    void controlledMedicinesNeedAPrescription() {
        ProductSpec spec = spec(ProductKind.MEDICINE, DosageForm.TABLET, false, ControlledClass.PSYCHOTROPIC,
                List.of(new IngredientSpec(1L, new BigDecimal("2"), StrengthUnit.MG)), List.of(TABLET, STRIP));
        assertThat(violations(spec)).containsExactly(CONTROLLED_NEEDS_PRESCRIPTION);
    }

    @Test
    void compositionRules() {
        ProductSpec spec = spec(ProductKind.MEDICINE, DosageForm.TABLET, false, ControlledClass.NONE, List.of(
                new IngredientSpec(1L, new BigDecimal("500"), null),
                new IngredientSpec(1L, new BigDecimal("500"), StrengthUnit.MG)), List.of(TABLET, STRIP));
        assertThat(violations(spec)).contains(STRENGTH_INCOMPLETE, DUPLICATE_INGREDIENT);
    }

    @Test
    void packRules() {
        PackSpec secondBase = pack("Single", "1", true, false, false);
        PackSpec half = pack("Half", "5.5", false, false, false);
        PackSpec sameName = pack("strip", "20", false, false, false);
        assertThat(violations(medicine(List.of(TABLET, STRIP, secondBase, half, sameName))))
                .contains(MULTIPLE_BASE_PACKS, PACK_QTY_INVALID, DUPLICATE_PACK_NAME);

        assertThat(violations(medicine(List.of(STRIP)))).contains(NO_BASE_PACK);
        assertThat(violations(medicine(List.of(pack("Tablet", "2", true, true, true)))))
                .contains(BASE_PACK_NOT_ONE);
    }

    @Test
    void exactlyOneUsableDefaultForSaleAndPurchase() {
        PackSpec unsellableDefault = new PackSpec(null, "Tablet", BigDecimal.ONE, true, false, true, true, true, true, List.of());
        assertThat(violations(medicine(List.of(unsellableDefault)))).contains(DEFAULT_NOT_USABLE, NO_SELLABLE_PACK);

        PackSpec noDefaults = new PackSpec(null, "Tablet", BigDecimal.ONE, true, true, true, false, false, true, List.of());
        assertThat(violations(medicine(List.of(noDefaults)))).contains(DEFAULT_SALE_COUNT, DEFAULT_PURCHASE_COUNT);
    }

    @Test
    void theBasePackCannotBeRetired() {
        PackSpec retiredBase = new PackSpec(1L, "Tablet", BigDecimal.ONE, true, true, true, true, false, false, List.of());
        assertThat(violations(medicine(List.of(retiredBase, STRIP)))).contains(NO_BASE_PACK);
    }

    @Test
    void barcodesAreNormalisedAndUniqueWithinTheProduct() {
        assertThat(normalizeBarcode(" 890 123 456 7890 ")).isEqualTo("8901234567890");
        PackSpec dup = new PackSpec(null, "Box", new BigDecimal("100"), false, true, true, false, false, true,
                List.of("8901234567890", "abc"));
        assertThat(violations(medicine(List.of(TABLET, STRIP, dup)))).contains(DUPLICATE_BARCODE, BARCODE_INVALID);
    }

    @Test
    void codesAreNormalised_andEveryProblemIsReportedTogether() {
        assertThat(normalizeCode("  cet-500 ")).isEqualTo("CET-500");
        ProductSpec bad = new ProductSpec("x", " ", null, null, null, null, null, null, null, null,
                false, ControlledClass.NONE, true, null, null, List.of(), List.of());
        assertThat(violations(bad)).contains(CODE_INVALID, NAME_REQUIRED, KIND_REQUIRED, BASE_UNIT_REQUIRED,
                VAT_CATEGORY_REQUIRED, NO_BASE_PACK);
        assertThatThrownBy(() -> check(bad)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.errorCode()).isEqualTo(CatalogErrors.PRODUCT_RULES_VIOLATED));
    }

    // ---- helpers ----

    private static PackSpec pack(String name, String qty, boolean base, boolean defaultSale, boolean defaultPurchase) {
        return new PackSpec(null, name, new BigDecimal(qty), base, true, true, defaultSale, defaultPurchase, true, List.of());
    }

    private static ProductSpec medicine(List<PackSpec> packs) {
        return spec(ProductKind.MEDICINE, DosageForm.TABLET, false, ControlledClass.NONE,
                List.of(new IngredientSpec(1L, new BigDecimal("500"), StrengthUnit.MG)), packs);
    }

    private static ProductSpec spec(ProductKind kind, DosageForm form, boolean prescription, ControlledClass controlled,
                                    List<IngredientSpec> ingredients, List<PackSpec> packs) {
        return new ProductSpec("CET-500", "Cetamol 500 mg", null, kind, null, null, form, "500 mg", 1L,
                VatCategory.EXEMPT, prescription, controlled, true, null, null, ingredients, packs);
    }
}