package np.pharmaplus.organization.internal;

import java.util.Map;
import java.util.Objects;

import org.hibernate.annotations.Nationalized;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import np.pharmaplus.organization.api.LocationType;
import np.pharmaplus.organization.api.OrganizationLimits;
import np.pharmaplus.shared.domain.BaseEntity;
import np.pharmaplus.shared.domain.Text;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.organization.api.OrganizationErrors;

/**
 * Where stock physically sits inside a branch (shelf area, store room, ward, quarantine cage).
 * Maps to dbo.location (V002). Every stock movement will reference a location.
 */
@Entity
@Table(name = "location")
public class Location extends BaseEntity {

    public static final int CODE_MAX = OrganizationLimits.CODE_MAX;
    public static final int NAME_MAX = OrganizationLimits.LOCATION_NAME_MAX;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false, updatable = false)
    private Branch branch;

    @Column(name = "code", nullable = false, updatable = false, length = CODE_MAX)
    private String code;

    @Nationalized
    @Column(name = "name", nullable = false, length = NAME_MAX)
    private String name;

    /**
     * Stored as text ('QUARANTINE'), never as a number: EnumType.ORDINAL would silently
     * corrupt data if anyone reordered the enum. Immutable: a quarantine cage doesn't
     * become a sales shelf; create a new location instead.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "location_type", nullable = false, updatable = false, length = OrganizationLimits.LOCATION_TYPE_MAX)
    private LocationType type;

    @Column(name = "allows_sale", nullable = false)
    private boolean allowsSale;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Location() { }   // for JPA

    public Location(Branch branch, String code, String name, LocationType type, boolean allowsSale) {
        this.branch = Objects.requireNonNull(branch, "branch");
        this.type = Objects.requireNonNull(type, "type");
        this.code = Text.code(code, "code");
        rename(name);
        if (allowsSale) {
            allowSale();
        }
    }

    public void rename(String name) {
        this.name = Text.required(name, "name", NAME_MAX);
    }

    /**
     * A real business rule a user can trip (e.g. ticking "allow sale" on a quarantine location),
     * so it throws BusinessException (HTTP 422), not IllegalArgumentException (500).
     * The database enforces the same rule (ck_location_no_sale_from_blocked) as a backstop.
     */
    public void allowSale() {
        if (!type.canAllowSale()) {
            throw new BusinessException(OrganizationErrors.SALE_NOT_ALLOWED,
                    "Sales are not allowed from a " + type + " location",
                    Map.of("locationType", type.name()));
        }
        this.allowsSale = true;
    }

    public void stopSale()   { this.allowsSale = false; }
    public void deactivate() { this.active = false; this.allowsSale = false; }
    public void activate()   { this.active = true; }

    public Branch getBranch()      { return branch; }
    public String getCode()        { return code; }
    public String getName()        { return name; }
    public LocationType getType()  { return type; }
    public boolean isAllowsSale()  { return allowsSale; }
    public boolean isActive()      { return active; }
}