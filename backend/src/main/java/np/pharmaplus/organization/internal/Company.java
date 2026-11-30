package np.pharmaplus.organization.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import np.pharmaplus.organization.api.OrganizationLimits;
import np.pharmaplus.shared.domain.BaseEntity;
import np.pharmaplus.shared.domain.Text;
import org.hibernate.annotations.Nationalized;

/**
 * The legal entity that issues invoices. Maps to dbo.company (V002).
 *
 * No public setters: state changes go through methods that say what they mean
 * (rename, updateContactDetails, deactivate), and every method keeps the rules.
 */
@Entity
@Table(name = "company")
public class Company extends BaseEntity {

    public static final int CODE_MAX = OrganizationLimits.CODE_MAX;
    public static final int NAME_MAX = OrganizationLimits.COMPANY_NAME_MAX;
    public static final int PAN_LENGTH = OrganizationLimits.PAN_LENGTH;
    public static final int LICENSE_MAX = OrganizationLimits.LICENSE_MAX;
    public static final int ADDRESS_MAX = OrganizationLimits.ADDRESS_MAX;
    public static final int PHONE_MAX = OrganizationLimits.PHONE_MAX;
    public static final int EMAIL_MAX = OrganizationLimits.EMAIL_MAX;

    /** Business key. Immutable: it appears on documents and in document numbers. */
    @Column(name = "code", nullable = false, updatable = false, length = CODE_MAX)
    private String code;

    @Nationalized
    @Column(name = "name", nullable = false, length = NAME_MAX)
    private String name;

    @Nationalized
    @Column(name = "legal_name", length = NAME_MAX)
    private String legalName;

    /** Immutable: a legal entity's PAN doesn't change. Corrections need an admin procedure. */
    @Column(name = "pan_vat_no", nullable = false, updatable = false, length = PAN_LENGTH)
    private String panVatNo;

    @Nationalized
    @Column(name = "dda_license_no", length = LICENSE_MAX)
    private String ddaLicenseNo;

    @Nationalized
    @Column(name = "address", length = ADDRESS_MAX)
    private String address;

    @Column(name = "phone", length = PHONE_MAX)
    private String phone;

    @Column(name = "email", length = EMAIL_MAX)
    private String email;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    /** Required by JPA (it creates the object, then fills the fields). Not for application code. */
    protected Company() { }

    public Company(String code, String name, String panVatNo) {
        this.code = Text.code(code, "code");
        this.panVatNo = Text.digits(panVatNo, "panVatNo", PAN_LENGTH);
        rename(name);
    }

    public void rename(String name) {
        this.name = Text.required(name, "name", NAME_MAX);
    }

    public void updateDetails(String legalName, String ddaLicenseNo, String address, String phone, String email) {
        this.legalName = Text.optional(legalName, "legalName", NAME_MAX);
        this.ddaLicenseNo = Text.optional(ddaLicenseNo, "ddaLicenseNo", LICENSE_MAX);
        this.address = Text.optional(address, "address", ADDRESS_MAX);
        this.phone = Text.optional(phone, "phone", PHONE_MAX);
        this.email = Text.optional(email, "email", EMAIL_MAX);
    }

    public void deactivate() { this.active = false; }
    public void activate()   { this.active = true; }

    public String getCode()         { return code; }
    public String getName()         { return name; }
    public String getLegalName()    { return legalName; }
    public String getPanVatNo()     { return panVatNo; }
    public String getDdaLicenseNo() { return ddaLicenseNo; }
    public String getAddress()      { return address; }
    public String getPhone()        { return phone; }
    public String getEmail()        { return email; }
    public boolean isActive()       { return active; }
}