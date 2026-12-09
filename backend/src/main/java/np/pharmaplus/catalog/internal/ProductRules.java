package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.ControlledClass;
import np.pharmaplus.catalog.api.ProductKind;
import np.pharmaplus.catalog.internal.ProductSpec.IngredientSpec;
import np.pharmaplus.catalog.internal.ProductSpec.PackSpec;
import np.pharmaplus.shared.error.BusinessException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Every rule about a product (ADR-020), checked together so the user sees all problems at once.
 * Pure: no Spring, no database. The database CHECKs (V015) are the backstop; uniqueness across products is the service's job.
 */
final class ProductRules {

    static final String CODE_INVALID = "CODE_INVALID";
    static final String NAME_REQUIRED = "NAME_REQUIRED";
    static final String KIND_REQUIRED = "KIND_REQUIRED";
    static final String BASE_UNIT_REQUIRED = "BASE_UNIT_REQUIRED";
    static final String VAT_CATEGORY_REQUIRED = "VAT_CATEGORY_REQUIRED";
    static final String COMPOSITION_REQUIRED = "COMPOSITION_REQUIRED";
    static final String COMPOSITION_NOT_ALLOWED = "COMPOSITION_NOT_ALLOWED";
    static final String DOSAGE_FORM_NOT_ALLOWED = "DOSAGE_FORM_NOT_ALLOWED";
    static final String MEDICINE_ONLY_FLAG = "MEDICINE_ONLY_FLAG";
    static final String CONTROLLED_NEEDS_PRESCRIPTION = "CONTROLLED_NEEDS_PRESCRIPTION";
    static final String DUPLICATE_INGREDIENT = "DUPLICATE_INGREDIENT";
    static final String STRENGTH_INCOMPLETE = "STRENGTH_INCOMPLETE";
    static final String NO_BASE_PACK = "NO_BASE_PACK";
    static final String MULTIPLE_BASE_PACKS = "MULTIPLE_BASE_PACKS";
    static final String BASE_PACK_NOT_ONE = "BASE_PACK_NOT_ONE";
    static final String PACK_NAME_REQUIRED = "PACK_NAME_REQUIRED";
    static final String PACK_QTY_INVALID = "PACK_QTY_INVALID";
    static final String DUPLICATE_PACK_NAME = "DUPLICATE_PACK_NAME";
    static final String NO_SELLABLE_PACK = "NO_SELLABLE_PACK";
    static final String NO_PURCHASABLE_PACK = "NO_PURCHASABLE_PACK";
    static final String DEFAULT_SALE_COUNT = "DEFAULT_SALE_COUNT";
    static final String DEFAULT_PURCHASE_COUNT = "DEFAULT_PURCHASE_COUNT";
    static final String DEFAULT_NOT_USABLE = "DEFAULT_NOT_USABLE";
    static final String BARCODE_INVALID = "BARCODE_INVALID";
    static final String DUPLICATE_BARCODE = "DUPLICATE_BARCODE";

    private static final Pattern CODE = Pattern.compile("[A-Z0-9-]{2,30}");
    private static final Pattern BARCODE = Pattern.compile("[A-Z0-9]{4,50}");

    private ProductRules() {}

    /** Trim + upper-case (Locale.ROOT). Codes and barcodes are always stored normalised. */
    static String normalizeCode(String raw) {
        return raw == null ? null : raw.strip().toUpperCase(Locale.ROOT);
    }

    /** Scanners sometimes add spaces; remove all whitespace, upper-case. */
    static String normalizeBarcode(String raw) {
        return raw == null ? null : raw.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
    }

    static void check(ProductSpec spec) {
        List<String> violations = violations(spec);
        if (!violations.isEmpty()) {
            throw new BusinessException(CatalogErrors.PRODUCT_RULES_VIOLATED,
                    "The product breaks one or more catalogue rules.", Map.of("violations", violations));
        }
    }

    static List<String> violations(ProductSpec spec) {
        Set<String> found = new java.util.LinkedHashSet<>();

        String code = normalizeCode(spec.code());
        if (code == null || !CODE.matcher(code).matches()) found.add(CODE_INVALID);
        if (spec.name() == null || spec.name().isBlank()) found.add(NAME_REQUIRED);
        if (spec.kind() == null) found.add(KIND_REQUIRED);
        if (spec.baseUnitId() == null) found.add(BASE_UNIT_REQUIRED);
        if (spec.vatCategory() == null) found.add(VAT_CATEGORY_REQUIRED);

        ProductKind kind = spec.kind();
        List<IngredientSpec> ingredients = spec.ingredients() == null ? List.of() : spec.ingredients();
        if (kind != null) {
            if (kind == ProductKind.MEDICINE && ingredients.isEmpty()) found.add(COMPOSITION_REQUIRED);
            if (!kind.hasComposition() && !ingredients.isEmpty()) found.add(COMPOSITION_NOT_ALLOWED);
            if (!kind.hasComposition() && spec.dosageForm() != null) found.add(DOSAGE_FORM_NOT_ALLOWED);
            if (kind != ProductKind.MEDICINE
                    && (spec.prescriptionRequired() || spec.controlledClass() != ControlledClass.NONE)) {
                found.add(MEDICINE_ONLY_FLAG);
            }
        }
        if (spec.controlledClass() != null && spec.controlledClass() != ControlledClass.NONE && !spec.prescriptionRequired()) {
            found.add(CONTROLLED_NEEDS_PRESCRIPTION);
        }

        Set<Long> generics = new HashSet<>();
        for (IngredientSpec i : ingredients) {
            if (i.genericId() != null && !generics.add(i.genericId())) found.add(DUPLICATE_INGREDIENT);
            boolean hasValue = i.strengthValue() != null;
            boolean hasUnit = i.strengthUnit() != null;
            if (hasValue != hasUnit || (hasValue && i.strengthValue().signum() <= 0)) found.add(STRENGTH_INCOMPLETE);
        }

        checkPacks(spec.packs() == null ? List.of() : spec.packs(), found);
        return new ArrayList<>(found);
    }

    private static void checkPacks(List<PackSpec> packs, Set<String> found) {
        Set<String> names = new HashSet<>();
        Set<String> barcodes = new HashSet<>();
        int bases = 0, defaultSales = 0, defaultPurchases = 0;
        boolean anySellable = false, anyPurchasable = false;

        for (PackSpec p : packs) {
            if (p.name() == null || p.name().isBlank()) {
                found.add(PACK_NAME_REQUIRED);
            } else if (!names.add(p.name().strip().toLowerCase(Locale.ROOT))) {
                found.add(DUPLICATE_PACK_NAME);
            }
            if (!isWholeAtLeastOne(p.baseQty())) found.add(PACK_QTY_INVALID);
            for (String raw : p.barcodes() == null ? List.<String>of() : p.barcodes()) {
                String barcode = normalizeBarcode(raw);
                if (barcode == null || !BARCODE.matcher(barcode).matches()) found.add(BARCODE_INVALID);
                else if (!barcodes.add(barcode)) found.add(DUPLICATE_BARCODE);
            }
            if (!p.active()) continue;                       // inactive packs are kept but don't count below
            if (p.base()) {
                bases++;
                if (p.baseQty() == null || p.baseQty().compareTo(BigDecimal.ONE) != 0) found.add(BASE_PACK_NOT_ONE);
            }
            anySellable |= p.sellable();
            anyPurchasable |= p.purchasable();
            if (p.defaultSale()) defaultSales++;
            if (p.defaultPurchase()) defaultPurchases++;
            if ((p.defaultSale() && !p.sellable()) || (p.defaultPurchase() && !p.purchasable())) found.add(DEFAULT_NOT_USABLE);
        }
        if (packs.stream().anyMatch(p -> p.base() && !p.active())) found.add(NO_BASE_PACK);   // the base pack can't be retired
        if (bases == 0) found.add(NO_BASE_PACK);
        if (bases > 1) found.add(MULTIPLE_BASE_PACKS);
        if (!anySellable) found.add(NO_SELLABLE_PACK);
        if (!anyPurchasable) found.add(NO_PURCHASABLE_PACK);
        if (defaultSales != 1) found.add(DEFAULT_SALE_COUNT);
        if (defaultPurchases != 1) found.add(DEFAULT_PURCHASE_COUNT);
    }

    private static boolean isWholeAtLeastOne(BigDecimal qty) {
        return qty != null && qty.compareTo(BigDecimal.ONE) >= 0 && qty.stripTrailingZeros().scale() <= 0;
    }

    /** For callers that need to compare a requested barcode set with what's stored. */
    static boolean sameBarcode(String a, String b) {
        return Objects.equals(normalizeBarcode(a), normalizeBarcode(b));
    }
}