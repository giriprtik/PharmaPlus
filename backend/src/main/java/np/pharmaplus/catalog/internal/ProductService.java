package np.pharmaplus.catalog.internal;

import np.pharmaplus.shared.text.SearchText;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.ControlledClass;
import np.pharmaplus.catalog.api.MasterDataDtos.PageView;
import np.pharmaplus.catalog.api.ProductDtos.IngredientView;
import np.pharmaplus.catalog.api.ProductDtos.PackView;
import np.pharmaplus.catalog.api.ProductDtos.ProductRequest;
import np.pharmaplus.catalog.api.ProductDtos.ProductSummary;
import np.pharmaplus.catalog.api.ProductDtos.ProductView;
import np.pharmaplus.catalog.api.ProductKind;
import np.pharmaplus.catalog.internal.ProductChangeRules.Stored;
import np.pharmaplus.catalog.internal.ProductChangeRules.StoredPack;
import np.pharmaplus.catalog.internal.ProductSpec.IngredientSpec;
import np.pharmaplus.catalog.internal.ProductSpec.PackSpec;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.error.BusinessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static np.pharmaplus.catalog.internal.MasterSupport.*;

/** The product aggregate (ADR-020): rules → references → cross-product uniqueness → two-phase write → audit. */
@Service
@Transactional
class ProductService {

    static final String ENTITY = "Product";

    private final ProductRepository products;
    private final BarcodeRepository barcodes;
    private final ProductCategoryRepository categories;
    private final ManufacturerRepository manufacturers;
    private final GenericRepository generics;
    private final UnitOfMeasureRepository units;
    private final AuditLog audit;
    private final EntityManager entityManager;
    private final CustomFieldRepository customFields;

    ProductService(ProductRepository products, BarcodeRepository barcodes, ProductCategoryRepository categories,
                   ManufacturerRepository manufacturers, GenericRepository generics, UnitOfMeasureRepository units,
                   AuditLog audit, EntityManager entityManager, CustomFieldRepository customFields) {
        this.products = products;
        this.barcodes = barcodes;
        this.categories = categories;
        this.manufacturers = manufacturers;
        this.generics = generics;
        this.units = units;
        this.audit = audit;
        this.entityManager = entityManager;
        this.customFields = customFields;
    }

    // ---- reads ----

    /** categoryId includes its sub-categories; genericId = products containing that generic. */
    @Transactional(readOnly = true)
    PageView<ProductSummary> search(String q, ProductKind kind, Long categoryId, Long genericId, Boolean active,
                                    int page, int size) {
        List<ProductCategory> allCategories = categories.findAll(BY_NAME);
        Collection<Long> categoryIds = categoryId == null ? List.of(-1L) : withDescendants(allCategories, categoryId);
        Page<Product> found = products.search(SearchText.contains(q), kind, active, categoryId == null, categoryIds,
                genericId, page(page, size));

        Map<Long, String> categoryNames = allCategories.stream()
                .collect(Collectors.toMap(ProductCategory::getId, ProductCategory::getName));
        Set<Long> manufacturerIds = found.stream().map(Product::getManufacturerId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> manufacturerNames = manufacturers.findAllById(manufacturerIds).stream()
                .collect(Collectors.toMap(Manufacturer::getId, Manufacturer::getName));
        return MasterSupport.view(found, p -> summary(p, categoryNames, manufacturerNames));
    }

    @Transactional(readOnly = true)
    ProductView get(long id) {
        return detail(load(id));
    }

    // ---- writes ----

    ProductView create(ProductRequest request) {
        String code = ProductRules.normalizeCode(request.code());
        ProductSpec spec = spec(code, request);
        List<String> violations = new ArrayList<>(ProductRules.violations(spec));
        violations.addAll(ProductChangeRules.forNew(spec));
        List<CustomField> activeFields = customFields.findByActive(true, CustomFieldRepository.ORDER);
        CustomFieldRules.Result custom = CustomFieldRules.check(
                activeFields.stream().map(CustomField::definition).toList(), request.customFields());
        reject(violations, custom.errors());
        if (products.existsByCode(code)) {
            throw new BusinessException(CatalogErrors.DUPLICATE_PRODUCT_CODE, "Another product already uses this code.",
                    Map.of("code", code));
        }
        checkReferences(spec, null);
        checkBarcodesFree(spec, null);

        Product product = new Product(code);
        product.applyDetails(spec);
        syncIngredients(product, spec.ingredients());
        syncPacks(product, spec.packs(), Map.of());
        syncCustomValues(product, custom.values(), ids(activeFields));
        Product saved = save(product);
        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_CREATED).entity(ENTITY, saved.getId())
                .after(withCustom(snapshot(saved), saved)));
        return detail(saved);
    }

    ProductView update(long id, ProductRequest request) {
        Product product = load(id);
        checkVersion(product, request.version());
        ProductSpec spec = spec(product.getCode(), request);
        List<String> violations = new ArrayList<>(ProductRules.violations(spec));
        violations.addAll(ProductChangeRules.violations(stored(product), request.code(), spec));
        List<CustomField> activeFields = customFields.findByActive(true, CustomFieldRepository.ORDER);
        CustomFieldRules.Result custom = CustomFieldRules.check(
                activeFields.stream().map(CustomField::definition).toList(), request.customFields());
        reject(violations, custom.errors());
        checkReferences(spec, product);
        checkBarcodesFree(spec, id);

        // Packs, barcodes and ingredients are their own rows (inverse side): editing only them would not bump the
        // product's version, so a concurrent edit would go unnoticed. Force it, and hold the row until commit.
        entityManager.lock(product, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        Map<String, Object> before = withCustom(snapshot(product), product);

        releaseUniques(product, spec);           // phase 1: free names, defaults, barcodes, removed ingredients
        products.flush();
        product.applyDetails(spec);              // phase 2: write the new state
        syncIngredients(product, spec.ingredients());
        Map<Long, PackUnit> existing = product.packs().stream()
                .collect(Collectors.toMap(PackUnit::getId, Function.identity()));
        syncPacks(product, spec.packs(), existing);
        syncCustomValues(product, custom.values(), ids(activeFields));
        Product saved = save(product);

        audit.record(AuditEvent.of(AuditAction.CATALOG_ENTRY_UPDATED).entity(ENTITY, id)
                .before(before).after(withCustom(snapshot(saved), saved)));
        return detail(saved);
    }

    ProductView activate(long id) {
        return setActive(id, true);
    }

    ProductView deactivate(long id) {
        return setActive(id, false);
    }

    private ProductView setActive(long id, boolean active) {
        Product product = load(id);
        if (product.isActive() == active) return detail(product);
        if (active) product.activate(); else product.deactivate();
        Product saved = products.saveAndFlush(product);
        audit.record(AuditEvent.of(active ? AuditAction.CATALOG_ENTRY_ACTIVATED : AuditAction.CATALOG_ENTRY_DEACTIVATED)
                .entity(ENTITY, id));
        return detail(saved);
    }

    // ---- checks ----

    private static void reject(List<String> violations, Map<String, String> customFieldErrors) {
        Set<String> all = new LinkedHashSet<>(violations);
        if (!customFieldErrors.isEmpty()) all.add(CustomFieldRules.CUSTOM_FIELD_INVALID);
        if (!all.isEmpty()) {
            throw new BusinessException(CatalogErrors.PRODUCT_RULES_VIOLATED, "The product breaks one or more catalogue rules.",
                    Map.of("violations", List.copyOf(all), "customFields", customFieldErrors));
        }
    }

    /** C16: new references must be active; one the product already uses may have been deactivated since. */
    private void checkReferences(ProductSpec spec, Product current) {
        requireUsable("categoryId", spec.categoryId(), current == null ? null : current.getCategoryId(),
                id -> categories.findById(id).map(ProductCategory::isActive));
        requireUsable("manufacturerId", spec.manufacturerId(), current == null ? null : current.getManufacturerId(),
                id -> manufacturers.findById(id).map(Manufacturer::isActive));
        requireUsable("baseUnitId", spec.baseUnitId(), current == null ? null : current.getBaseUnitId(),
                id -> units.findById(id).map(UnitOfMeasure::isActive));

        Set<Long> currentGenerics = current == null ? Set.of() : current.ingredients().stream()
                .map(ProductIngredient::getGenericId).collect(Collectors.toSet());
        List<Long> ids = spec.ingredients().stream().map(IngredientSpec::genericId).toList();
        Map<Long, Boolean> activeById = generics.findAllById(ids).stream()
                .collect(Collectors.toMap(Generic::getId, Generic::isActive));
        for (int i = 0; i < ids.size(); i++) {
            Boolean active = activeById.get(ids.get(i));
            if (active == null || (!active && !currentGenerics.contains(ids.get(i)))) {
                throw missingReference("ingredients[" + i + "].genericId");
            }
        }
    }

    private static void requireUsable(String field, Long id, Long currentId, Function<Long, Optional<Boolean>> activeOf) {
        if (id == null) return;
        Optional<Boolean> active = activeOf.apply(id);
        if (active.isEmpty() || (!active.get() && !id.equals(currentId))) throw missingReference(field);
    }

    private void checkBarcodesFree(ProductSpec spec, Long productId) {
        List<String> wanted = spec.packs().stream().flatMap(p -> p.barcodes().stream()).toList();
        if (wanted.isEmpty()) return;
        for (Object[] owner : barcodes.owners(wanted)) {
            if (!owner[1].equals(productId)) {
                throw new BusinessException(CatalogErrors.DUPLICATE_BARCODE, "Another product already uses this barcode.",
                        Map.of("barcode", (String) owner[0]));
            }
        }
    }

    // ---- two-phase write ----

    private static void releaseUniques(Product product, ProductSpec spec) {
        Set<Long> keptGenerics = spec.ingredients().stream().map(IngredientSpec::genericId).collect(Collectors.toSet());
        product.ingredients().removeIf(i -> !keptGenerics.contains(i.getGenericId()));

        Map<Long, PackSpec> wanted = spec.packs().stream().filter(p -> p.id() != null)
                .collect(Collectors.toMap(PackSpec::id, Function.identity()));
        for (PackUnit pack : product.packs()) {
            PackSpec want = wanted.get(pack.getId());                   // present: PACK_MISSING was checked
            Set<String> keep = new HashSet<>(want.barcodes());
            pack.barcodes().removeIf(b -> !keep.contains(b.getCode()));
            pack.releaseUniques(!pack.getName().equals(want.name().strip()),
                    pack.isDefaultSale() && !want.defaultSale(), pack.isDefaultPurchase() && !want.defaultPurchase());
        }
    }

    private static void syncIngredients(Product product, List<IngredientSpec> wanted) {
        Map<Long, ProductIngredient> have = product.ingredients().stream()
                .collect(Collectors.toMap(ProductIngredient::getGenericId, Function.identity()));
        for (int k = 0; k < wanted.size(); k++) {
            IngredientSpec w = wanted.get(k);
            ProductIngredient existing = have.get(w.genericId());
            if (existing != null) {
                existing.update(w.strengthValue(), w.strengthUnit(), k);
            } else {
                product.ingredients().add(new ProductIngredient(product, w.genericId(), w.strengthValue(), w.strengthUnit(), k));
            }
        }
    }

    private static void syncPacks(Product product, List<PackSpec> wanted, Map<Long, PackUnit> existing) {
        for (PackSpec w : wanted) {
            PackUnit pack = w.id() == null ? addPack(product) : existing.get(w.id());
            pack.apply(w);
            Set<String> have = pack.barcodes().stream().map(Barcode::getCode).collect(Collectors.toCollection(HashSet::new));
            for (String code : w.barcodes()) {
                if (have.add(code)) pack.barcodes().add(new Barcode(pack, code));
            }
        }
    }

    private static PackUnit addPack(Product product) {
        PackUnit pack = new PackUnit(product);
        product.packs().add(pack);
        return pack;
    }

    /** Pre-checks give the precise error; this maps the race (another admin won) and rethrows anything else. */
    private Product save(Product product) {
        try {
            return products.saveAndFlush(product);
        } catch (DataIntegrityViolationException e) {
            String message = String.valueOf(e.getMostSpecificCause().getMessage());
            if (message.contains("uq_product_code")) {
                throw new BusinessException(CatalogErrors.DUPLICATE_PRODUCT_CODE, "Another product already uses this code.");
            }
            if (message.contains("uq_barcode_code")) {
                throw new BusinessException(CatalogErrors.DUPLICATE_BARCODE, "Another product already uses this barcode.");
            }
            throw e;
        }
    }

    // ---- mapping ----

    private static ProductSpec spec(String code, ProductRequest r) {
        List<IngredientSpec> ingredients = Optional.ofNullable(r.ingredients()).orElse(List.of()).stream()
                .map(i -> new IngredientSpec(i.genericId(), i.strengthValue(), i.strengthUnit())).toList();
        List<PackSpec> packs = Optional.ofNullable(r.packs()).orElse(List.of()).stream()
                .map(p -> new PackSpec(p.id(), p.name(), p.baseQty(), p.base(), p.sellable(), p.purchasable(),
                        p.defaultSale(), p.defaultPurchase(), p.active(),
                        Optional.ofNullable(p.barcodes()).orElse(List.of()).stream().map(ProductRules::normalizeBarcode).toList()))
                .toList();
        return new ProductSpec(code, r.name(), r.localName(), r.kind(), r.categoryId(), r.manufacturerId(), r.dosageForm(),
                r.strengthText(), r.baseUnitId(), r.vatCategory(), r.prescriptionRequired(),
                r.controlledClass() == null ? ControlledClass.NONE : r.controlledClass(),
                r.expiryTracked() == null || r.expiryTracked(), r.ddaRegistrationNo(), r.hsCode(), ingredients, packs);
    }

    private static Stored stored(Product p) {
        return new Stored(p.getCode(), p.getBaseUnitId(),
                p.packs().stream().map(k -> new StoredPack(k.getId(), k.getBaseQty(), k.isBase())).toList());
    }

    private Product load(long id) {
        return products.findById(id).orElseThrow(() -> notFound(ENTITY, id));
    }

    private static List<Long> withDescendants(List<ProductCategory> all, long root) {
        Set<Long> result = new LinkedHashSet<>(List.of(root));
        Deque<Long> todo = new ArrayDeque<>(List.of(root));
        while (!todo.isEmpty()) {
            Long parent = todo.pop();
            for (ProductCategory c : all) {
                if (parent.equals(c.getParentId()) && result.add(c.getId())) todo.push(c.getId());   // add() guards loops
            }
        }
        return List.copyOf(result);
    }

    /** Values of active fields follow the request; values of inactive fields are kept untouched (C20). */
    private static void syncCustomValues(Product product, Map<Long, String> wanted, Set<Long> activeFieldIds) {
        product.customValues().removeIf(v -> activeFieldIds.contains(v.getFieldId()) && !wanted.containsKey(v.getFieldId()));
        Map<Long, ProductCustomValue> have = product.customValues().stream()
                .collect(Collectors.toMap(ProductCustomValue::getFieldId, Function.identity()));
        wanted.forEach((fieldId, value) -> {
            ProductCustomValue existing = have.get(fieldId);
            if (existing != null) existing.update(value);
            else product.customValues().add(new ProductCustomValue(product, fieldId, value));
        });
    }

    private static Set<Long> ids(List<CustomField> fields) {
        return fields.stream().map(CustomField::getId).collect(Collectors.toSet());
    }

    /** field code → value, in definition order; includes values of inactive fields. */
    private Map<String, String> customValues(Product p) {
        Map<Long, String> byField = p.customValues().stream()
                .collect(Collectors.toMap(ProductCustomValue::getFieldId, ProductCustomValue::getValue));
        Map<String, String> result = new LinkedHashMap<>();
        if (byField.isEmpty()) return result;
        for (CustomField f : customFields.findAll(CustomFieldRepository.ORDER)) {
            String value = byField.get(f.getId());
            if (value != null) result.put(f.getCode(), value);
        }
        return result;
    }

    private Map<String, Object> withCustom(Map<String, Object> snapshot, Product p) {
        snapshot.put("customFields", customValues(p));
        return snapshot;
    }

    private static Map<String, Object> snapshot(Product p) {
        return fields("code", p.getCode(), "name", p.getName(), "kind", p.getKind().name(),
                "categoryId", p.getCategoryId(), "manufacturerId", p.getManufacturerId(), "baseUnitId", p.getBaseUnitId(),
                "vatCategory", p.getVatCategory().name(), "prescriptionRequired", p.isPrescriptionRequired(),
                "controlledClass", p.getControlledClass().name(), "expiryTracked", p.isExpiryTracked(),
                "ingredients", p.ingredients().stream()
                        .sorted(Comparator.comparingInt(ProductIngredient::getSortOrder))
                        .map(i -> i.getGenericId() + (i.getStrengthValue() == null ? ""
                                : " " + i.getStrengthValue().stripTrailingZeros().toPlainString() + " " + i.getStrengthUnit()))
                        .toList(),
                "packs", p.packs().stream()
                        .sorted(Comparator.comparing(PackUnit::getBaseQty))
                        .map(k -> k.getName() + "=" + k.getBaseQty().stripTrailingZeros().toPlainString()
                                + (k.isBase() ? " base" : "") + (k.isDefaultSale() ? " sale-default" : "")
                                + (k.isDefaultPurchase() ? " purchase-default" : "") + (k.isActive() ? "" : " inactive")
                                + " " + k.barcodes().stream().map(Barcode::getCode).sorted().toList())
                        .toList());
    }

    private ProductView detail(Product p) {
        String categoryName = p.getCategoryId() == null ? null
                : categories.findById(p.getCategoryId()).map(ProductCategory::getName).orElse(null);
        String manufacturerName = p.getManufacturerId() == null ? null
                : manufacturers.findById(p.getManufacturerId()).map(Manufacturer::getName).orElse(null);
        String unitCode = units.findById(p.getBaseUnitId()).map(UnitOfMeasure::getCode).orElse(null);

        List<ProductIngredient> ingredients = p.ingredients().stream()
                .sorted(Comparator.comparingInt(ProductIngredient::getSortOrder)).toList();
        Map<Long, String> genericNames = generics.findAllById(ingredients.stream().map(ProductIngredient::getGenericId).toList())
                .stream().collect(Collectors.toMap(Generic::getId, Generic::getName));

        return new ProductView(p.getId(), p.getCode(), p.getName(), p.getLocalName(), p.getKind(),
                p.getCategoryId(), categoryName, p.getManufacturerId(), manufacturerName,
                p.getDosageForm(), p.getStrengthText(), p.getBaseUnitId(), unitCode, p.getVatCategory(),
                p.isPrescriptionRequired(), p.getControlledClass(), p.isExpiryTracked(),
                p.getDdaRegistrationNo(), p.getHsCode(), p.isActive(), version(p),
                ingredients.stream().map(i -> new IngredientView(i.getGenericId(), genericNames.get(i.getGenericId()),
                        i.getStrengthValue(), i.getStrengthUnit())).toList(),
                p.packs().stream()
                        .sorted(Comparator.comparing(PackUnit::getBaseQty).thenComparing(PackUnit::getName))
                        .map(k -> new PackView(k.getId(), k.getName(), k.getBaseQty(), k.isBase(), k.isSellable(),
                                k.isPurchasable(), k.isDefaultSale(), k.isDefaultPurchase(), k.isActive(),
                                k.barcodes().stream().map(Barcode::getCode).sorted().toList()))
                        .toList(),
                customValues(p));
    }

    private static ProductSummary summary(Product p, Map<Long, String> categoryNames, Map<Long, String> manufacturerNames) {
        return new ProductSummary(p.getId(), p.getCode(), p.getName(), p.getLocalName(), p.getKind(), p.getStrengthText(),
                categoryNames.get(p.getCategoryId()), manufacturerNames.get(p.getManufacturerId()),
                p.isPrescriptionRequired(), p.getControlledClass(), p.isActive());
    }
}