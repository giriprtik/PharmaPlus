package np.pharmaplus.catalog.internal;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import np.pharmaplus.catalog.api.ControlledClass;
import np.pharmaplus.catalog.api.DosageForm;
import np.pharmaplus.catalog.api.ProductKind;
import np.pharmaplus.catalog.api.VatCategory;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The catalogue aggregate (ADR-020): product + composition + packs (+ their barcodes), edited together.
 * Collections are justified here: the product owns its parts and always loads/edits them as one (standards §4).
 * Composition rows are replaced on edit (orphanRemoval); packs are never deleted (DENY DELETE), only deactivated.
 */
@Entity
@Table(name = "product")
class Product extends BaseEntity {

    @Column(name = "code", nullable = false, updatable = false, length = 30)
    private String code;

    @Nationalized @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Nationalized @Column(name = "local_name", length = 200)
    private String localName;

    @Enumerated(EnumType.STRING) @Column(name = "kind", nullable = false, length = 30)
    private ProductKind kind;

    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "manufacturer_id")
    private Long manufacturerId;

    @Enumerated(EnumType.STRING) @Column(name = "dosage_form", length = 30)
    private DosageForm dosageForm;

    @Nationalized @Column(name = "strength_text", length = 60)
    private String strengthText;

    @Column(name = "base_unit_id", nullable = false)
    private Long baseUnitId;

    @Enumerated(EnumType.STRING) @Column(name = "vat_category", nullable = false, length = 30)
    private VatCategory vatCategory;

    @Column(name = "prescription_required", nullable = false)
    private boolean prescriptionRequired;

    @Enumerated(EnumType.STRING) @Column(name = "controlled_class", nullable = false, length = 30)
    private ControlledClass controlledClass = ControlledClass.NONE;

    @Column(name = "expiry_tracked", nullable = false)
    private boolean expiryTracked = true;

    @Column(name = "dda_registration_no", length = 40)
    private String ddaRegistrationNo;

    @Column(name = "hs_code", length = 12)
    private String hsCode;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "product", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<ProductIngredient> ingredients = new LinkedHashSet<>();

    @OneToMany(mappedBy = "product", fetch = FetchType.LAZY, cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    private Set<PackUnit> packs = new LinkedHashSet<>();

    protected Product() {}

    /** Only through the service, after ProductRules.check(spec). */
    Product(String code) {
        this.code = code;
    }

    void applyDetails(ProductSpec spec) {
        this.name = spec.name().strip();
        this.localName = blankToNull(spec.localName());
        this.kind = spec.kind();
        this.categoryId = spec.categoryId();
        this.manufacturerId = spec.manufacturerId();
        this.dosageForm = spec.dosageForm();
        this.strengthText = blankToNull(spec.strengthText());
        this.baseUnitId = spec.baseUnitId();
        this.vatCategory = spec.vatCategory();
        this.prescriptionRequired = spec.prescriptionRequired();
        this.controlledClass = spec.controlledClass() == null ? ControlledClass.NONE : spec.controlledClass();
        this.expiryTracked = spec.expiryTracked();
        this.ddaRegistrationNo = blankToNull(spec.ddaRegistrationNo());
        this.hsCode = blankToNull(spec.hsCode());
    }

    void activate() { active = true; }
    void deactivate() { active = false; }

    Set<ProductIngredient> ingredients() { return ingredients; }
    Set<PackUnit> packs() { return packs; }

    @OneToMany(mappedBy = "product", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<ProductCustomValue> customValues = new LinkedHashSet<>();

    Set<ProductCustomValue> customValues() { return customValues; }

    String getCode() { return code; }
    String getName() { return name; }
    String getLocalName() { return localName; }
    ProductKind getKind() { return kind; }
    Long getCategoryId() { return categoryId; }
    Long getManufacturerId() { return manufacturerId; }
    DosageForm getDosageForm() { return dosageForm; }
    String getStrengthText() { return strengthText; }
    Long getBaseUnitId() { return baseUnitId; }
    VatCategory getVatCategory() { return vatCategory; }
    boolean isPrescriptionRequired() { return prescriptionRequired; }
    ControlledClass getControlledClass() { return controlledClass; }
    boolean isExpiryTracked() { return expiryTracked; }
    String getDdaRegistrationNo() { return ddaRegistrationNo; }
    String getHsCode() { return hsCode; }
    boolean isActive() { return active; }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}