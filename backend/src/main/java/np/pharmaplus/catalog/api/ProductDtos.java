package np.pharmaplus.catalog.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Product aggregate over HTTP. Bean validation covers shape and length only; the meaning (ADR-020 rules) comes back
 * as 422 PRODUCT_RULES_VIOLATED with every violated rule at once.
 */
public final class ProductDtos {

    private ProductDtos() {}

    public record IngredientRequest(@NotNull Long genericId, BigDecimal strengthValue, StrengthUnit strengthUnit) {}

    /** id null = new pack. Booleans are required in practice (missing = false). */
    public record PackRequest(Long id, @Size(max = 40) String name, BigDecimal baseQty, boolean base,
                              boolean sellable, boolean purchasable, boolean defaultSale, boolean defaultPurchase,
                              boolean active, @Size(max = 20) List<@NotBlank @Size(max = 60) String> barcodes) {}

    /**
     * Create: code required, version ignored. Update: version required; code may be omitted, and if sent must be unchanged.
     * Update must list every existing pack (C19).
     */
    public record ProductRequest(@Size(max = 30) String code, @Size(max = 200) String name, @Size(max = 200) String localName,
                                 ProductKind kind, Long categoryId, Long manufacturerId, DosageForm dosageForm,
                                 @Size(max = 60) String strengthText, Long baseUnitId, VatCategory vatCategory,
                                 boolean prescriptionRequired, ControlledClass controlledClass, Boolean expiryTracked,
                                 @Size(max = 40) String ddaRegistrationNo, @Size(max = 12) String hsCode,
                                 @Valid @Size(max = 20) List<IngredientRequest> ingredients,
                                 @Valid @Size(max = 10) List<PackRequest> packs,
                                 @Size(max = 50) java.util.Map<@Size(max = 40) String, @Size(max = 500) String> customFields,
                                 Long version) {}

    public record IngredientView(long genericId, String genericName, BigDecimal strengthValue, StrengthUnit strengthUnit) {}

    public record PackView(long id, String name, BigDecimal baseQty, boolean base, boolean sellable, boolean purchasable,
                           boolean defaultSale, boolean defaultPurchase, boolean active, List<String> barcodes) {}

    public record ProductView(long id, String code, String name, String localName, ProductKind kind,
                              Long categoryId, String categoryName, Long manufacturerId, String manufacturerName,
                              DosageForm dosageForm, String strengthText, long baseUnitId, String baseUnitCode,
                              VatCategory vatCategory, boolean prescriptionRequired, ControlledClass controlledClass,
                              boolean expiryTracked, String ddaRegistrationNo, String hsCode, boolean active, long version,
                              List<IngredientView> ingredients, List<PackView> packs, 
                              java.util.Map<String, String> customFields) {}

    public record ProductSummary(long id, String code, String name, String localName, ProductKind kind, String strengthText,
                                 String categoryName, String manufacturerName, boolean prescriptionRequired,
                                 ControlledClass controlledClass, boolean active) {}
    
    /**
     * A scanned barcode: the product and the pack it identifies. saleable = product active, pack active and sellable;
     * the POS must not sell when it's false, but can still show why.
     */
    public record BarcodeMatch(String barcode, long productId, String productCode, String productName, String localName,
        ProductKind kind, String strengthText, String baseUnitCode,
        boolean prescriptionRequired, ControlledClass controlledClass, boolean expiryTracked,
        boolean productActive, long packId, String packName, BigDecimal packBaseQty,
        boolean packSellable, boolean packActive, boolean saleable) {}
}