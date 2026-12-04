package np.pharmaplus.catalog.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

@Entity
@Table(name = "manufacturer")
class Manufacturer extends BaseEntity {

    @Column(name = "code", nullable = false, updatable = false, length = 30)
    private String code;

    @Nationalized
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Nationalized
    @Column(name = "country", length = 60)
    private String country;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Manufacturer() {}

    Manufacturer(String code, String name, String country) {
        this.code = code;
        this.name = name;
        this.country = country;
    }

    void update(String name, String country) {
        this.name = name;
        this.country = country;
    }

    void activate() { active = true; }
    void deactivate() { active = false; }

    String getCode() { return code; }
    String getName() { return name; }
    String getCountry() { return country; }
    boolean isActive() { return active; }
}