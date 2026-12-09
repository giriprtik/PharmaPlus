package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.ProductCatalog;
import np.pharmaplus.catalog.api.ProductCatalog.PackFacts;
import np.pharmaplus.catalog.api.VatCategory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;

@Service
@Transactional(readOnly = true)
class ProductCatalogService implements ProductCatalog {

    private final ProductRepository products;
    private final JdbcTemplate jdbc;

    ProductCatalogService(ProductRepository products, JdbcTemplate jdbc) {
        this.products = products;
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ProductFacts> facts(long productId) {
        return products.findById(productId)
                .map(p -> new ProductFacts(p.getId(), p.getKind(), p.isExpiryTracked(), p.isActive()));
    }

    @Override
    public Optional<PackFacts> pack(long productId, long packId) {
        return jdbc.query("""
                SELECT pu.id, pu.product_id, pu.name, pu.base_qty, pu.purchasable, pu.is_active,
                       p.is_active AS product_active, p.vat_category
                FROM dbo.pack_unit pu JOIN dbo.product p ON p.id = pu.product_id
                WHERE pu.id = ? AND pu.product_id = ?""",
                (rs, i) -> new PackFacts(rs.getLong("id"), rs.getLong("product_id"), rs.getString("name"),
                        rs.getBigDecimal("base_qty"), rs.getBoolean("purchasable"), rs.getBoolean("is_active"),
                        rs.getBoolean("product_active"), VatCategory.valueOf(rs.getString("vat_category"))),
                packId, productId).stream().findFirst();
    }
}