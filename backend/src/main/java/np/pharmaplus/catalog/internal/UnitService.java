package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.MasterDataDtos.CreateUnitRequest;
import np.pharmaplus.catalog.api.MasterDataDtos.UnitView;
import np.pharmaplus.catalog.api.MasterDataDtos.UpdateUnitRequest;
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
class UnitService {

    static final String ENTITY = "UnitOfMeasure";

    private final UnitOfMeasureRepository units;
    private final AuditLog audit;

    UnitService(UnitOfMeasureRepository units, AuditLog audit) {
        this.units = units;
        this.audit = audit;
    }

    /** Small list (tens): no paging. */
    @Transactional(readOnly = true)
    List<UnitView> all(Boolean active) {
        var found = active == null ? units.findAll(BY_NAME) : units.findByActive(active, BY_NAME);
        return found.stream().map(UnitService::view).toList();
    }

    UnitView create(CreateUnitRequest request) {
        String code = unitCode(request.code());
        String name = request.name().strip();
        if (units.existsByCode(code)) throw duplicate(CatalogErrors.DUPLICATE_CODE, "code");
        if (units.existsByName(name)) throw duplicate(CatalogErrors.DUPLICATE_NAME, "name");

        UnitOfMeasure saved = saveChecked(() -> units.saveAndFlush(new UnitOfMeasure(code, name)));
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_CREATED).entity(ENTITY, saved.getId()).after(snapshot(saved)));
        return view(saved);
    }

    UnitView update(long id, UpdateUnitRequest request) {
        UnitOfMeasure unit = load(id);
        checkVersion(unit, request.version());
        String name = request.name().strip();
        if (units.existsByNameAndIdNot(name, id)) throw duplicate(CatalogErrors.DUPLICATE_NAME, "name");

        Map<String, Object> before = snapshot(unit);
        unit.rename(name);
        UnitOfMeasure saved = saveChecked(() -> units.saveAndFlush(unit));
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_UPDATED).entity(ENTITY, id).before(before).after(snapshot(saved)));
        return view(saved);
    }

    UnitView activate(long id) {
        return setActive(id, true);
    }

    UnitView deactivate(long id) {
        return setActive(id, false);
    }

    private UnitView setActive(long id, boolean active) {
        UnitOfMeasure unit = load(id);
        if (unit.isActive() == active) return view(unit);
        if (active) unit.activate(); else unit.deactivate();
        UnitOfMeasure saved = units.saveAndFlush(unit);
        audit.record(AuditEvent.of(active ? AuditAction.CATALOG_ENTRY_ACTIVATED : AuditAction.CATALOG_ENTRY_DEACTIVATED)
                .entity(ENTITY, id));
        return view(saved);
    }

    private UnitOfMeasure load(long id) {
        return units.findById(id).orElseThrow(() -> notFound(ENTITY, id));
    }

    private static Map<String, Object> snapshot(UnitOfMeasure u) {
        return fields("code", u.getCode(), "name", u.getName());
    }

    private static UnitView view(UnitOfMeasure u) {
        return new UnitView(u.getId(), u.getCode(), u.getName(), u.isActive(), version(u));
    }
}