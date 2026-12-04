package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.ControlledClass;
import np.pharmaplus.catalog.api.DosageForm;
import np.pharmaplus.catalog.api.ProductKind;
import np.pharmaplus.catalog.api.StrengthUnit;
import np.pharmaplus.catalog.api.VatCategory;

import java.math.BigDecimal;
import java.util.List;

record ProductSpec(String code, String name, String localName, ProductKind kind, Long categoryId, Long manufacturerId,
                   DosageForm dosageForm, String strengthText, Long baseUnitId, VatCategory vatCategory,
                   boolean prescriptionRequired, ControlledClass controlledClass, boolean expiryTracked,
                   String ddaRegistrationNo, String hsCode, List<IngredientSpec> ingredients, List<PackSpec> packs) {

    record IngredientSpec(Long genericId, BigDecimal strengthValue, StrengthUnit strengthUnit) {}

    /** id null = new pack. Inactive packs stay (no deletes) but don't count for the base/sellable/default rules. */
    record PackSpec(Long id, String name, BigDecimal baseQty, boolean base, boolean sellable, boolean purchasable,
                    boolean defaultSale, boolean defaultPurchase, boolean active, List<String> barcodes) {}
}