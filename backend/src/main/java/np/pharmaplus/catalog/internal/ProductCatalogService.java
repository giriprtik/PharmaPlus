package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.ProductCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@Transactional(readOnly = true)
class ProductCatalogService implements ProductCatalog {

    private final ProductRepository products;

    ProductCatalogService(ProductRepository products) {
        this.products = products;
    }

    @Override
    public Optional<ProductFacts> facts(long productId) {
        return products.findById(productId)
                .map(p -> new ProductFacts(p.getId(), p.getKind(), p.isExpiryTracked(), p.isActive()));
    }
}