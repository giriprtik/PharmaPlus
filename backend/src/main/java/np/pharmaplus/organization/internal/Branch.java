package np.pharmaplus.organization.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import np.pharmaplus.organization.api.OrganizationLimits;
import np.pharmaplus.shared.domain.BaseEntity;
import np.pharmaplus.shared.domain.Text;
import org.hibernate.annotations.Nationalized;

import java.util.Objects;

/**
 * A physical site (pharmacy, warehouse, hospital store) belonging to a company.
 * Maps to dbo.branch (V002). Each branch can hold its own DDA licence.
 */
@Entity
@Table(name = "branch")
public class Branch extends BaseEntity {

    public static final int CODE_MAX = OrganizationLimits.CODE_MAX;
    public static final int NAME_MAX = OrganizationLimits.BRANCH_NAME_MAX;
    public static final int LICENSE_MAX = OrganizationLimits.LICENSE_MAX;
    public static final int ADDRESS_MAX = OrganizationLimits.ADDRESS_MAX;
    public static final int PHONE_MAX = OrganizationLimits.PHONE_MAX;

    /**
     * LAZY: loading a branch does NOT load its company until you call getCompany().
     * optional = false + updatable = false: a branch always has a company and never moves to another.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false, updatable = false)
    private Company company;

    /** Unique within the company. Immutable: used in document numbers and location codes. */
    @Column(name = "code", nullable = false, updatable = false, length = CODE_MAX)
    private String code;

    @Nationalized
    @Column(name = "name", nullable = false, length = NAME_MAX)
    private String name;

    @Nationalized
    @Column(name = "dda_license_no", length = LICENSE_MAX)
    private String ddaLicenseNo;

    @Nationalized
    @Column(name = "address", length = ADDRESS_MAX)
    private String address;

    @Column(name = "phone", length = PHONE_MAX)
    private String phone;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Branch() { }   // for JPA

    public Branch(Company company, String code, String name) {
        this.company = Objects.requireNonNull(company, "company");
        this.code = Text.code(code, "code");
        rename(name);
    }

    public void rename(String name) {
        this.name = Text.required(name, "name", NAME_MAX);
    }

    public void updateDetails(String ddaLicenseNo, String address, String phone) {
        this.ddaLicenseNo = Text.optional(ddaLicenseNo, "ddaLicenseNo", LICENSE_MAX);
        this.address = Text.optional(address, "address", ADDRESS_MAX);
        this.phone = Text.optional(phone, "phone", PHONE_MAX);
    }

    public void deactivate() { this.active = false; }
    public void activate()   { this.active = true; }

    public Company getCompany()     { return company; }
    public String getCode()         { return code; }
    public String getName()         { return name; }
    public String getDdaLicenseNo() { return ddaLicenseNo; }
    public String getAddress()      { return address; }
    public String getPhone()        { return phone; }
    public boolean isActive()       { return active; }
}