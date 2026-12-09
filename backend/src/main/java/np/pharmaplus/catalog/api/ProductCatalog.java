package np.pharmaplus.catalog.api;

import java.util.Optional;

/** Read-only facts other modules need about a product (inventory, later sales). */
public interface ProductCatalog {

    record ProductFacts(long id, ProductKind kind, boolean expiryTracked, boolean active) {}

    Optional<ProductFacts> facts(long productId);
}