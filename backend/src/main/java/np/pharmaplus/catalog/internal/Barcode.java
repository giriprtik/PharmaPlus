package np.pharmaplus.catalog.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import np.pharmaplus.shared.domain.BaseEntity;

@Entity
@Table(name = "barcode")
class Barcode extends BaseEntity {

    @Column(name = "code", nullable = false, updatable = false, length = 50)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pack_unit_id", nullable = false, updatable = false)
    private PackUnit pack;

    protected Barcode() {}

    Barcode(PackUnit pack, String code) {
        this.pack = pack;
        this.code = code;
    }

    String getCode() { return code; }
    PackUnit getPack() { return pack; }
}