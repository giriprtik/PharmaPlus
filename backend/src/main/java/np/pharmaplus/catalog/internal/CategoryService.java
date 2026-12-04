package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.MasterDataDtos.CategoryView;
import np.pharmaplus.catalog.api.MasterDataDtos.CreateCategoryRequest;
import np.pharmaplus.catalog.api.MasterDataDtos.UpdateCategoryRequest;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static np.pharmaplus.catalog.internal.MasterSupport.*;

/** ADR-020 C17: ≤ 3 levels, no cycles, unique names among siblings, no active child under an inactive parent. */
@Service
@Transactional
class CategoryService {

    static final String ENTITY = "ProductCategory";
    static final String PARENT_INACTIVE = "PARENT_INACTIVE";
    static final String HAS_ACTIVE_CHILDREN = "HAS_ACTIVE_CHILDREN";

    private final ProductCategoryRepository categories;
    private final AuditLog audit;

    CategoryService(ProductCategoryRepository categories, AuditLog audit) {
        this.categories = categories;
        this.audit = audit;
    }

    /** Flat list; the client builds the tree from parentId. */
    @Transactional(readOnly = true)
    List<CategoryView> all(Boolean active) {
        var found = active == null ? categories.findAll(BY_NAME) : categories.findByActive(active, BY_NAME);
        return found.stream().map(CategoryService::view).toList();
    }

    CategoryView create(CreateCategoryRequest request) {
        String code = code(request.code(), 2, 30);
        String name = request.name().strip();
        if (categories.existsByCode(code)) throw duplicate(CatalogErrors.DUPLICATE_CODE, "code");
        checkPlacement(null, request.parentId());
        if (categories.siblingNamed(request.parentId(), name, null)) throw duplicate(CatalogErrors.DUPLICATE_NAME, "name");

        ProductCategory saved = saveChecked(() -> categories.saveAndFlush(new ProductCategory(request.parentId(), code, name)));
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_CREATED).entity(ENTITY, saved.getId()).after(snapshot(saved)));
        return view(saved);
    }

    CategoryView update(long id, UpdateCategoryRequest request) {
        ProductCategory category = load(id);
        checkVersion(category, request.version());
        String name = request.name().strip();
        if (!Objects.equals(category.getParentId(), request.parentId())) checkPlacement(id, request.parentId());
        if (categories.siblingNamed(request.parentId(), name, id)) throw duplicate(CatalogErrors.DUPLICATE_NAME, "name");

        Map<String, Object> before = snapshot(category);
        category.rename(name);
        category.moveUnder(request.parentId());
        ProductCategory saved = saveChecked(() -> categories.saveAndFlush(category));
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_UPDATED).entity(ENTITY, id).before(before).after(snapshot(saved)));
        return view(saved);
    }

    CategoryView activate(long id) {
        ProductCategory category = load(id);
        if (category.isActive()) return view(category);
        if (category.getParentId() != null && !load(category.getParentId()).isActive()) throw treeInvalid(PARENT_INACTIVE);
        category.activate();
        return toggled(category, AuditAction.CATALOG_ENTRY_ACTIVATED);
    }

    CategoryView deactivate(long id) {
        ProductCategory category = load(id);
        if (!category.isActive()) return view(category);
        if (categories.existsByParentIdAndActiveTrue(id)) throw treeInvalid(HAS_ACTIVE_CHILDREN);
        category.deactivate();
        return toggled(category, AuditAction.CATALOG_ENTRY_DEACTIVATED);
    }

    private CategoryView toggled(ProductCategory category, AuditAction action) {
        ProductCategory saved = categories.saveAndFlush(category);
        audit.record(AuditEvent.of(action).entity(ENTITY, saved.getId()));
        return view(saved);
    }

    /** Parent must exist and be active; the move must keep the tree ≤ 3 levels and acyclic. */
    private void checkPlacement(Long node, Long parentId) {
        if (parentId != null && categories.findById(parentId).filter(ProductCategory::isActive).isEmpty()) {
            throw missingReference("parentId");
        }
        Map<Long, Long> parentOf = new HashMap<>();       // HashMap: top-level categories map to null
        categories.findAll(BY_NAME).forEach(c -> parentOf.put(c.getId(), c.getParentId()));
        String problem = CategoryTree.problem(parentOf, node, parentId);
        if (problem != null) throw treeInvalid(problem);
    }

    private ProductCategory load(long id) {
        return categories.findById(id).orElseThrow(() -> notFound(ENTITY, id));
    }

    private static Map<String, Object> snapshot(ProductCategory c) {
        return fields("code", c.getCode(), "name", c.getName(), "parentId", c.getParentId());
    }

    private static CategoryView view(ProductCategory c) {
        return new CategoryView(c.getId(), c.getParentId(), c.getCode(), c.getName(), c.isActive(), version(c));
    }
}