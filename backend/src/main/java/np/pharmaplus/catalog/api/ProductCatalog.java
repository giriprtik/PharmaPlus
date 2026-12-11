package np.pharmaplus.catalog.api;

import java.util.Optional;

/** Read-only facts other modules need about a product (inventory, later sales). */
public interface ProductCatalog {

    record ProductFacts(long id, ProductKind kind, boolean expiryTracked, boolean active) {}

    Optional<ProductFacts> facts(long productId);

    /** A product's pack as procurement needs it. Empty if the pack doesn't exist or belongs to another product. */
    record PackFacts(long packId, long productId, String packName, java.math.BigDecimal packSize, boolean purchasable,
        boolean packActive, boolean productActive, VatCategory vatCategory, boolean sellable,
        boolean prescriptionRequired) {}

    Optional<PackFacts> pack(long productId, long packId);

    /** The product's base pack (size 1): sales price uneven batch splits in base units. */
    Optional<PackFacts> basePack(long productId);
}