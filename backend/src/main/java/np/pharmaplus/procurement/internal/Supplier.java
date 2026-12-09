package np.pharmaplus.procurement.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

@Entity
@Table(name = "supplier")
class Supplier extends BaseEntity {

    @Column(name = "code", nullable = false, updatable = false, length = 30)
    private String code;

    @Nationalized
    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "pan_vat_no", nullable = false, length = 9)
    private String panVatNo;

    @Nationalized
    @Column(name = "dda_license_no", length = 50)
    private String ddaLicenseNo;

    @Nationalized
    @Column(name = "address", length = 300)
    private String address;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "email", length = 254)
    private String email;

    @Nationalized
    @Column(name = "contact_person", length = 100)
    private String contactPerson;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Supplier() {}

    Supplier(String code, String name, String panVatNo, String ddaLicenseNo, String address, String phone, String email,
             String contactPerson) {
        this.code = code;
        update(name, panVatNo, ddaLicenseNo, address, phone, email, contactPerson);
    }

    void update(String name, String panVatNo, String ddaLicenseNo, String address, String phone, String email,
                String contactPerson) {
        this.name = name;
        this.panVatNo = panVatNo;
        this.ddaLicenseNo = ddaLicenseNo;
        this.address = address;
        this.phone = phone;
        this.email = email;
        this.contactPerson = contactPerson;
    }

    void activate() { active = true; }
    void deactivate() { active = false; }

    String getCode() { return code; }
    String getName() { return name; }
    String getPanVatNo() { return panVatNo; }
    String getDdaLicenseNo() { return ddaLicenseNo; }
    String getAddress() { return address; }
    String getPhone() { return phone; }
    String getEmail() { return email; }
    String getContactPerson() { return contactPerson; }
    boolean isActive() { return active; }
}