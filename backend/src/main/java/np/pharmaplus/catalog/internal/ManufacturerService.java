package np.pharmaplus.catalog.internal;

import np.pharmaplus.shared.text.SearchText;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.MasterDataDtos.CreateManufacturerRequest;
import np.pharmaplus.catalog.api.MasterDataDtos.ManufacturerView;
import np.pharmaplus.catalog.api.MasterDataDtos.PageView;
import np.pharmaplus.catalog.api.MasterDataDtos.UpdateManufacturerRequest;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static np.pharmaplus.catalog.internal.MasterSupport.*;

@Service
@Transactional
class ManufacturerService {

    static final String ENTITY = "Manufacturer";

    private final ManufacturerRepository manufacturers;
    private final AuditLog audit;

    ManufacturerService(ManufacturerRepository manufacturers, AuditLog audit) {
        this.manufacturers = manufacturers;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    PageView<ManufacturerView> search(String q, Boolean active, int page, int size) {
        return MasterSupport.view(manufacturers.search(SearchText.contains(q), active, page(page, size)),
                ManufacturerService::view);
    }

    @Transactional(readOnly = true)
    ManufacturerView get(long id) {
        return view(load(id));
    }

    ManufacturerView create(CreateManufacturerRequest request) {
        String code = code(request.code(), 2, 30);
        String name = request.name().strip();
        if (manufacturers.existsByCode(code)) throw duplicate(CatalogErrors.DUPLICATE_CODE, "code");
        if (manufacturers.existsByName(name)) throw duplicate(CatalogErrors.DUPLICATE_NAME, "name");

        Manufacturer saved = saveChecked(() -> manufacturers.saveAndFlush(
                new Manufacturer(code, name, optional(request.country()))));
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_CREATED).entity(ENTITY, saved.getId()).after(snapshot(saved)));
        return view(saved);
    }

    ManufacturerView update(long id, UpdateManufacturerRequest request) {
        Manufacturer manufacturer = load(id);
        checkVersion(manufacturer, request.version());
        String name = request.name().strip();
        if (manufacturers.existsByNameAndIdNot(name, id)) throw duplicate(CatalogErrors.DUPLICATE_NAME, "name");

        Map<String, Object> before = snapshot(manufacturer);
        manufacturer.update(name, optional(request.country()));
        Manufacturer saved = saveChecked(() -> manufacturers.saveAndFlush(manufacturer));
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_UPDATED).entity(ENTITY, id).before(before).after(snapshot(saved)));
        return view(saved);
    }

    ManufacturerView activate(long id) {
        return setActive(id, true);
    }

    ManufacturerView deactivate(long id) {
        return setActive(id, false);
    }

    /** Idempotent: no change → no audit entry. C16: hides it from pickers; products using it are unaffected. */
    private ManufacturerView setActive(long id, boolean active) {
        Manufacturer manufacturer = load(id);
        if (manufacturer.isActive() == active) return view(manufacturer);
        if (active) manufacturer.activate(); else manufacturer.deactivate();
        Manufacturer saved = manufacturers.saveAndFlush(manufacturer);
        audit.record(AuditEvent.of(active ? AuditAction.CATALOG_ENTRY_ACTIVATED : AuditAction.CATALOG_ENTRY_DEACTIVATED)
                .entity(ENTITY, id));
        return view(saved);
    }

    private Manufacturer load(long id) {
        return manufacturers.findById(id).orElseThrow(() -> notFound(ENTITY, id));
    }

    private static Map<String, Object> snapshot(Manufacturer m) {
        return fields("code", m.getCode(), "name", m.getName(), "country", m.getCountry());
    }

    private static ManufacturerView view(Manufacturer m) {
        return new ManufacturerView(m.getId(), m.getCode(), m.getName(), m.getCountry(), m.isActive(), version(m));
    }
}