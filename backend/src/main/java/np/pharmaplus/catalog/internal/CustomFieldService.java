package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.CustomFieldDtos.CreateCustomFieldRequest;
import np.pharmaplus.catalog.api.CustomFieldDtos.CustomFieldView;
import np.pharmaplus.catalog.api.CustomFieldDtos.UpdateCustomFieldRequest;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static np.pharmaplus.catalog.internal.MasterSupport.*;

@Service
@Transactional
class CustomFieldService {

    static final String ENTITY = "CustomField";

    private final CustomFieldRepository fields;
    private final AuditLog audit;

    CustomFieldService(CustomFieldRepository fields, AuditLog audit) {
        this.fields = fields;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    List<CustomFieldView> all(Boolean active) {
        var found = active == null ? fields.findAll(CustomFieldRepository.ORDER)
                : fields.findByActive(active, CustomFieldRepository.ORDER);
        return found.stream().map(CustomFieldService::view).toList();
    }

    CustomFieldView create(CreateCustomFieldRequest request) {
        String code = fieldCode(request.code());
        String name = request.name().strip();
        List<String> options = CustomFieldRules.options(request.type(), request.options());
        if (fields.existsByCode(code)) throw duplicate(CatalogErrors.DUPLICATE_CODE, "code");
        if (fields.existsByName(name)) throw duplicate(CatalogErrors.DUPLICATE_NAME, "name");

        CustomField saved = saveChecked(() -> fields.saveAndFlush(
                new CustomField(code, name, request.type(), options, request.required(), request.sortOrder())));
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_CREATED).entity(ENTITY, saved.getId()).after(snapshot(saved)));
        return view(saved);
    }

    CustomFieldView update(long id, UpdateCustomFieldRequest request) {
        CustomField field = load(id);
        checkVersion(field, request.version());
        String name = request.name().strip();
        List<String> options = CustomFieldRules.options(field.getType(), request.options());
        CustomFieldRules.checkNoOptionRemoved(field.optionList(), options);
        if (fields.existsByNameAndIdNot(name, id)) throw duplicate(CatalogErrors.DUPLICATE_NAME, "name");

        Map<String, Object> before = snapshot(field);
        field.update(name, options, request.required(), request.sortOrder());
        CustomField saved = saveChecked(() -> fields.saveAndFlush(field));
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_UPDATED).entity(ENTITY, id).before(before).after(snapshot(saved)));
        return view(saved);
    }

    CustomFieldView activate(long id) {
        return setActive(id, true);
    }

    CustomFieldView deactivate(long id) {
        return setActive(id, false);
    }

    private CustomFieldView setActive(long id, boolean active) {
        CustomField field = load(id);
        if (field.isActive() == active) return view(field);
        if (active) field.activate(); else field.deactivate();
        CustomField saved = fields.saveAndFlush(field);
        audit.record(AuditEvent.of(active ? AuditAction.CATALOG_ENTRY_ACTIVATED : AuditAction.CATALOG_ENTRY_DEACTIVATED)
                .entity(ENTITY, id));
        return view(saved);
    }

    private CustomField load(long id) {
        return fields.findById(id).orElseThrow(() -> notFound(ENTITY, id));
    }

    private static Map<String, Object> snapshot(CustomField f) {
        return fields("code", f.getCode(), "name", f.getName(), "type", f.getType().name(), "options", f.optionList(),
                "required", f.isRequired(), "sortOrder", f.getSortOrder());
    }

    private static CustomFieldView view(CustomField f) {
        return new CustomFieldView(f.getId(), f.getCode(), f.getName(), f.getType(), f.optionList(), f.isRequired(),
                f.getSortOrder(), f.isActive(), version(f));
    }
}