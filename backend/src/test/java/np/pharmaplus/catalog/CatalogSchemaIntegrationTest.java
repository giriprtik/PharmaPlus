package np.pharmaplus.catalog;

import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** ADR-020: the database enforces the catalogue rules even if Java has a bug. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CatalogSchemaIntegrationTest extends AbstractIntegrationTest {

    private static final String AUDIT = "SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test'";
    private static final List<String> KINDS = List.of("MEDICINE", "SUPPLEMENT", "MEDICAL_DEVICE", "MEDICAL_SUPPLY",
            "PERSONAL_CARE", "COSMETIC", "BABY_CARE", "GENERAL");

    @Autowired JdbcTemplate jdbc;

    @Test
    void genericUnitsAndStarterCategoriesAreSeeded() {
        List<String> units = jdbc.queryForList("SELECT code FROM dbo.unit_of_measure", String.class);
        assertThat(units).contains("TABLET", "CAPSULE", "PIECE", "PAIR", "ROLL", "ML", "G")
                .doesNotContain("DIAPER", "PAD", "STRIP", "BOX");          // item and pack names are not units

        List<String> categories = jdbc.queryForList(
                "SELECT code FROM dbo.product_category WHERE parent_id IS NULL", String.class);
        assertThat(categories).contains("MEDICINES", "MEDICAL-SUPPLIES", "PERSONAL-CARE", "BABY-CARE");
    }

    @Test
    void everyKindIsAccepted_andEveryProductIsExpiryTrackedByDefault() {
        for (String kind : KINDS) {
            long id = product(kind, null, false, "NONE");
            assertThat(jdbc.queryForObject("SELECT expiry_tracked FROM dbo.product WHERE id = ?", Boolean.class, id)).isTrue();
        }
    }

    @Test
    void prescriptionAndControlledClassOnlyOnMedicines() {
        assertThat(product("MEDICINE", "TABLET", true, "PSYCHOTROPIC")).isPositive();
        assertThatThrownBy(() -> product("MEDICAL_SUPPLY", null, true, "NONE")).hasMessageContaining("ck_product_medicine_only");
        assertThatThrownBy(() -> product("PERSONAL_CARE", null, false, "NARCOTIC")).hasMessageContaining("ck_product_medicine_only");
    }

    @Test
    void dosageFormOnlyOnMedicinesAndSupplements() {
        assertThat(product("SUPPLEMENT", "POWDER", false, "NONE")).isPositive();
        assertThatThrownBy(() -> product("MEDICAL_SUPPLY", "TABLET", false, "NONE"))
                .hasMessageContaining("ck_product_dosage_form_kind");
    }

    @Test
    void exactlyOneBasePackOfOne_andWholeQuantities() {
        long p = product("MEDICINE", "TABLET", false, "NONE");
        pack(p, "Tablet", "1", true, true);
        pack(p, "Strip", "10", false, false);

        assertThatThrownBy(() -> pack(p, "Single", "1", true, false)).hasMessageContaining("uq_pack_unit_one_base");
        long other = product("MEDICINE", "TABLET", false, "NONE");
        assertThatThrownBy(() -> pack(other, "Tablet", "2", true, false)).hasMessageContaining("ck_pack_unit_base_is_one");
        assertThatThrownBy(() -> pack(p, "Half strip", "5.5", false, false)).hasMessageContaining("ck_pack_unit_base_qty");
        assertThatThrownBy(() -> pack(p, "Strip", "20", false, false)).hasMessageContaining("uq_pack_unit_product_name");
    }

    @Test
    void oneDefaultSalePackPerProduct() {
        long p = product("MEDICAL_SUPPLY", null, false, "NONE");
        pack(p, "Piece", "1", true, true);
        assertThatThrownBy(() -> pack(p, "Box", "100", false, true)).hasMessageContaining("uq_pack_unit_one_default_sale");
    }

    @Test
    void barcodesAreUniqueAcrossTheInstallation_andUppercaseAlphanumeric() {
        long a = pack(product("PERSONAL_CARE", null, false, "NONE"), "Pack", "1", true, true);
        long b = pack(product("PERSONAL_CARE", null, false, "NONE"), "Pack", "1", true, true);
        String code = "890" + System.nanoTime();
        barcode(code, a);

        assertThatThrownBy(() -> barcode(code, b)).hasMessageContaining("uq_barcode_code");
        assertThatThrownBy(() -> barcode("abc-123", b)).hasMessageContaining("ck_barcode_code");
    }

    @Test
    void strengthNeedsBothValueAndUnit() {
        long p = product("MEDICINE", "TABLET", false, "NONE");
        long g = generic();
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO dbo.product_ingredient (product_id, generic_id, strength_value, strength_unit, sort_order, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, 500, NULL, 1, %s)""".formatted(AUDIT), p, g)).hasMessageContaining("ck_product_ingredient_strength");
    }

    @Test
    void theApplicationCannotDeleteCatalogueMasters() {
        long p = product("MEDICINE", "TABLET", false, "NONE");
        long pk = pack(p, "Tablet", "1", true, true);

        assertThatThrownBy(() -> jdbc.update("DELETE FROM dbo.pack_unit WHERE id = ?", pk)).hasMessageContaining("DELETE");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM dbo.product WHERE id = ?", p)).hasMessageContaining("DELETE");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM dbo.generic WHERE id = ?", generic())).hasMessageContaining("DELETE");
    }

    @Test
    void everyJavaEnumValueIsAcceptedByTheDatabase() {
        for (var kind : np.pharmaplus.catalog.api.ProductKind.values()) {
            product(kind.name(), null, false, "NONE");
        }
        for (var form : np.pharmaplus.catalog.api.DosageForm.values()) {
            product("MEDICINE", form.name(), false, "NONE");
        }
        for (var cls : np.pharmaplus.catalog.api.ControlledClass.values()) {
            product("MEDICINE", null, true, cls.name());
        }
    }

    // ---- helpers ----

    private long product(String kind, String dosageForm, boolean prescription, String controlled) {
        return jdbc.queryForObject("""
                INSERT INTO dbo.product (code, name, kind, dosage_form, base_unit_id, vat_category, prescription_required,
                                         controlled_class, created_at, created_by, updated_at, updated_by)
                OUTPUT inserted.id
                VALUES (?, N'Test item', ?, ?, (SELECT id FROM dbo.unit_of_measure WHERE code = 'PIECE'), 'EXEMPT', ?, ?, %s)"""
                .formatted(AUDIT), Long.class, unique("PRD-").toUpperCase(), kind, dosageForm, prescription, controlled);
    }

    private long pack(long productId, String name, String baseQty, boolean base, boolean defaultSale) {
        return jdbc.queryForObject("""
                INSERT INTO dbo.pack_unit (product_id, name, base_qty, is_base, is_default_sale, created_at, created_by, updated_at, updated_by)
                OUTPUT inserted.id VALUES (?, ?, CAST(? AS DECIMAL(19,4)), ?, ?, %s)""".formatted(AUDIT),
                Long.class, productId, name, baseQty, base, defaultSale);
    }

    private void barcode(String code, long packId) {
        jdbc.update("INSERT INTO dbo.barcode (code, pack_unit_id, created_at, created_by, updated_at, updated_by) VALUES (?, ?, %s)"
                .formatted(AUDIT), code, packId);
    }

    private long generic() {
        String code = unique("GEN-").toUpperCase();
        return jdbc.queryForObject("""
                INSERT INTO dbo.generic (code, name, created_at, created_by, updated_at, updated_by)
                OUTPUT inserted.id VALUES (?, ?, %s)""".formatted(AUDIT), Long.class, code, "Generic " + code);
    }
}