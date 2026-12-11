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

    private static final String PACK_SQL = """
        SELECT pu.id, pu.product_id, pu.name, pu.base_qty, pu.purchasable, pu.is_active, pu.sellable,
               p.is_active AS product_active, p.vat_category, p.prescription_required
        FROM dbo.pack_unit pu JOIN dbo.product p ON p.id = pu.product_id
        """;

    private static PackFacts packFacts(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        return new PackFacts(rs.getLong("id"), rs.getLong("product_id"), rs.getString("name"), rs.getBigDecimal("base_qty"),
                rs.getBoolean("purchasable"), rs.getBoolean("is_active"), rs.getBoolean("product_active"),
                VatCategory.valueOf(rs.getString("vat_category")), rs.getBoolean("sellable"),
                rs.getBoolean("prescription_required"));
    }

    @Override
    public Optional<PackFacts> pack(long productId, long packId) {
        return jdbc.query(PACK_SQL + "WHERE pu.id = ? AND pu.product_id = ?", ProductCatalogService::packFacts,
                packId, productId).stream().findFirst();
    }

    @Override
    public Optional<PackFacts> basePack(long productId) {
        return jdbc.query(PACK_SQL + "WHERE pu.product_id = ? AND pu.is_base = 1", ProductCatalogService::packFacts,
                productId).stream().findFirst();
    }
}