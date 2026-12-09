package np.pharmaplus.catalog.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

@Entity
@Table(name = "product_custom_value")
class ProductCustomValue extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @Column(name = "field_id", nullable = false, updatable = false)
    private Long fieldId;

    @Nationalized @Column(name = "value", nullable = false, length = 500)
    private String value;

    protected ProductCustomValue() {}

    ProductCustomValue(Product product, Long fieldId, String value) {
        this.product = product;
        this.fieldId = fieldId;
        this.value = value;
    }

    void update(String value) { this.value = value; }

    Long getFieldId() { return fieldId; }
    String getValue() { return value; }
}