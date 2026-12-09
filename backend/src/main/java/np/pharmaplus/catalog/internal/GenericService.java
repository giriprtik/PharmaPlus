package np.pharmaplus.catalog.internal;

import np.pharmaplus.shared.text.SearchText;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.MasterDataDtos.CreateGenericRequest;
import np.pharmaplus.catalog.api.MasterDataDtos.GenericView;
import np.pharmaplus.catalog.api.MasterDataDtos.PageView;
import np.pharmaplus.catalog.api.MasterDataDtos.UpdateGenericRequest;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static np.pharmaplus.catalog.internal.MasterSupport.*;

@Service
@Transactional
class GenericService {

    static final String ENTITY = "Generic";

    private final GenericRepository generics;
    private final AuditLog audit;

    GenericService(GenericRepository generics, AuditLog audit) {
        this.generics = generics;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    PageView<GenericView> search(String q, Boolean active, int page, int size) {
        return MasterSupport.view(generics.search(SearchText.contains(q), active, page(page, size)),
                GenericService::view);
    }

    @Transactional(readOnly = true)
    GenericView get(long id) {
        return view(load(id));
    }

    GenericView create(CreateGenericRequest request) {
        String code = code(request.code(), 2, 30);
        String name = request.name().strip();
        if (generics.existsByCode(code)) throw duplicate(CatalogErrors.DUPLICATE_CODE, "code");
        if (generics.existsByName(name)) throw duplicate(CatalogErrors.DUPLICATE_NAME, "name");

        Generic saved = saveChecked(() -> generics.saveAndFlush(new Generic(code, name)));
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_CREATED).entity(ENTITY, saved.getId()).after(snapshot(saved)));
        return view(saved);
    }

    GenericView update(long id, UpdateGenericRequest request) {
        Generic generic = load(id);
        checkVersion(generic, request.version());
        String name = request.name().strip();
        if (generics.existsByNameAndIdNot(name, id)) throw duplicate(CatalogErrors.DUPLICATE_NAME, "name");

        Map<String, Object> before = snapshot(generic);
        generic.update(name);
        Generic saved = saveChecked(() -> generics.saveAndFlush(generic));
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_UPDATED).entity(ENTITY, id).before(before).after(snapshot(saved)));
        return view(saved);
    }

    GenericView activate(long id) {
        return setActive(id, true);
    }

    GenericView deactivate(long id) {
        return setActive(id, false);
    }

    /** Idempotent: no change → no audit entry. C16: hides it from pickers; products using it are unaffected. */
    private GenericView setActive(long id, boolean active) {
        Generic generic = load(id);
        if (generic.isActive() == active) return view(generic);
        if (active) generic.activate(); else generic.deactivate();
        Generic saved = generics.saveAndFlush(generic);
        audit.record(AuditEvent.of(active ? AuditAction.CATALOG_ENTRY_ACTIVATED : AuditAction.CATALOG_ENTRY_DEACTIVATED)
                .entity(ENTITY, id));
        return view(saved);
    }

    private Generic load(long id) {
        return generics.findById(id).orElseThrow(() -> notFound(ENTITY, id));
    }

    private static Map<String, Object> snapshot(Generic g) {
        return fields("code", g.getCode(), "name", g.getName());
    }

    private static GenericView view(Generic g) {
        return new GenericView(g.getId(), g.getCode(), g.getName(), g.isActive(), version(g));
    }
}