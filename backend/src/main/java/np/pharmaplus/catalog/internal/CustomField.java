package np.pharmaplus.catalog.internal;

import jakarta.persistence.*;
import np.pharmaplus.catalog.api.CustomFieldType;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.util.Arrays;
import java.util.List;

@Entity
@Table(name = "product_custom_field")
class CustomField extends BaseEntity {

    @Column(name = "code", nullable = false, updatable = false, length = 40)
    private String code;

    @Nationalized @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING) @Column(name = "field_type", nullable = false, updatable = false, length = 20)
    private CustomFieldType type;

    /** SELECT only: one option per line. */
    @Nationalized @Column(name = "options", length = 4000)
    private String options;

    @Column(name = "is_required", nullable = false)
    private boolean required;

    @Column(name = "sort_order", nullable = false)
    private Short sortOrder;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected CustomField() {}

    CustomField(String code, String name, CustomFieldType type, List<String> options, boolean required, int sortOrder) {
        this.code = code;
        this.type = type;
        update(name, options, required, sortOrder);
    }

    void update(String name, List<String> options, boolean required, int sortOrder) {
        this.name = name;
        this.options = options.isEmpty() ? null : String.join("\n", options);
        this.required = required;
        this.sortOrder = (short) sortOrder;
    }

    void activate() { active = true; }
    void deactivate() { active = false; }

    CustomFieldRules.Definition definition() {
        return new CustomFieldRules.Definition(getId(), code, type, optionList(), required);
    }

    List<String> optionList() {
        return options == null ? List.of() : Arrays.asList(options.split("\n"));
    }

    String getCode() { return code; }
    String getName() { return name; }
    CustomFieldType getType() { return type; }
    boolean isRequired() { return required; }
    int getSortOrder() { return sortOrder; }
    boolean isActive() { return active; }
}