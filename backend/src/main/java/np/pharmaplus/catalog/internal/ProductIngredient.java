package np.pharmaplus.catalog.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import np.pharmaplus.catalog.api.StrengthUnit;
import np.pharmaplus.shared.domain.BaseEntity;

import java.math.BigDecimal;

@Entity
@Table(name = "product_ingredient")
class ProductIngredient extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @Column(name = "generic_id", nullable = false)
    private Long genericId;

    @Column(name = "strength_value", precision = 19, scale = 4)
    private BigDecimal strengthValue;

    @Enumerated(EnumType.STRING) @Column(name = "strength_unit", length = 10)
    private StrengthUnit strengthUnit;

    @Column(name = "sort_order", nullable = false)
    private Byte sortOrder;

    protected ProductIngredient() {}

    ProductIngredient(Product product, Long genericId, BigDecimal strengthValue, StrengthUnit strengthUnit, int sortOrder) {
        this.product = product;
        this.genericId = genericId;
        this.strengthValue = strengthValue;
        this.strengthUnit = strengthUnit;
        this.sortOrder = (byte) sortOrder;
    }

    Long getGenericId() { return genericId; }
    BigDecimal getStrengthValue() { return strengthValue; }
    StrengthUnit getStrengthUnit() { return strengthUnit; }
    int getSortOrder() { return sortOrder; }

    void update(BigDecimal strengthValue, StrengthUnit strengthUnit, int sortOrder) {
        this.strengthValue = strengthValue;
        this.strengthUnit = strengthUnit;
        this.sortOrder = (byte) sortOrder;
    }
}