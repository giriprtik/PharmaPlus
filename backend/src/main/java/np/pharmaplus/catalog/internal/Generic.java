package np.pharmaplus.catalog.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

@Entity
@Table(name = "generic")
class Generic extends BaseEntity {

    @Column(name = "code", nullable = false, updatable = false, length = 30)
    private String code;

    @Nationalized
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Generic() {}

    Generic(String code, String name) {
        this.code = code;
        this.name = name;
    }

    void update(String name, String country) {
        this.name = name;
    }

    void activate() { active = true; }
    void deactivate() { active = false; }

    String getCode() { return code; }
    String getName() { return name; }
    boolean isActive() { return active; }
}