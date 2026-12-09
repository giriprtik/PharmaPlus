package np.pharmaplus.catalog.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

@Entity
@Table(name = "product_category")
class ProductCategory extends BaseEntity {

    static final int MAX_DEPTH = 3;

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "code", nullable = false, updatable = false, length = 30)
    private String code;

    @Nationalized
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected ProductCategory() {}

    ProductCategory(Long parentId, String code, String name) {
        this.parentId = parentId;
        this.code = code;
        this.name = name;
    }

    void rename(String name) { this.name = name; }
    void moveUnder(Long parentId) { this.parentId = parentId; }      // depth/cycle checked by the service
    void activate() { active = true; }
    void deactivate() { active = false; }

    Long getParentId() { return parentId; }
    String getCode() { return code; }
    String getName() { return name; }
    boolean isActive() { return active; }
}