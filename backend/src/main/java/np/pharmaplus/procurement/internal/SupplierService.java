package np.pharmaplus.procurement.internal;

import np.pharmaplus.procurement.api.ProcurementErrors;
import np.pharmaplus.procurement.api.SupplierDtos.CreateSupplierRequest;
import np.pharmaplus.procurement.api.SupplierDtos.PageView;
import np.pharmaplus.procurement.api.SupplierDtos.SupplierView;
import np.pharmaplus.procurement.api.SupplierDtos.UpdateSupplierRequest;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.text.SearchText;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** ADR-022 P1. Same shape as the catalogue masters (MasterSupport is catalogue-internal; F86 moves the shared bits). */
@Service
@Transactional
class SupplierService {

    static final String ENTITY = "Supplier";
    static final int MAX_PAGE_SIZE = 100;

    private static final Pattern CODE = Pattern.compile("[A-Z0-9-]{2,30}");
    private static final Pattern PAN = Pattern.compile("[0-9]{9}");
    private static final Pattern PHONE = Pattern.compile("[0-9+ -]{6,20}");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final SupplierRepository suppliers;
    private final AuditLog audit;

    SupplierService(SupplierRepository suppliers, AuditLog audit) {
        this.suppliers = suppliers;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    PageView<SupplierView> search(String q, Boolean active, int page, int size) {
        Page<Supplier> found = suppliers.search(SearchText.contains(q), active, PageRequest.of(Math.max(page, 0),
                Math.clamp(size, 1, MAX_PAGE_SIZE), Sort.by("name").and(Sort.by("id"))));
        return new PageView<>(found.map(SupplierService::view).getContent(), found.getNumber(), found.getSize(),
                found.getTotalElements());
    }

    @Transactional(readOnly = true)
    SupplierView get(long id) {
        return view(load(id));
    }

    SupplierView create(CreateSupplierRequest r) {
        String code = code(r.code());
        String pan = pan(r.panVatNo());
        Contact contact = contact(r.phone(), r.email());
        if (suppliers.existsByCode(code)) throw duplicateCode();
        if (suppliers.existsByPanVatNo(pan)) throw duplicatePan();

        Supplier saved = saveChecked(() -> suppliers.saveAndFlush(new Supplier(code, r.name().strip(), pan,
                optional(r.ddaLicenseNo()), optional(r.address()), contact.phone(), contact.email(),
                optional(r.contactPerson()))));
        audit.record(AuditEvent.of(AuditAction.SUPPLIER_CREATED).entity(ENTITY, saved.getId()).after(snapshot(saved)));
        return view(saved);
    }

    SupplierView update(long id, UpdateSupplierRequest r) {
        Supplier supplier = load(id);
        checkVersion(supplier, r.version());
        String pan = pan(r.panVatNo());
        Contact contact = contact(r.phone(), r.email());
        if (suppliers.existsByPanVatNoAndIdNot(pan, id)) throw duplicatePan();

        Map<String, Object> before = snapshot(supplier);
        supplier.update(r.name().strip(), pan, optional(r.ddaLicenseNo()), optional(r.address()), contact.phone(),
                contact.email(), optional(r.contactPerson()));
        Supplier saved = saveChecked(() -> suppliers.saveAndFlush(supplier));
        audit.record(AuditEvent.of(AuditAction.SUPPLIER_UPDATED).entity(ENTITY, id).before(before).after(snapshot(saved)));
        return view(saved);
    }

    SupplierView activate(long id) {
        return setActive(id, true);
    }

    SupplierView deactivate(long id) {
        return setActive(id, false);
    }

    /** Idempotent: no change → no audit entry. Hides it from pickers; existing documents keep pointing at it. */
    private SupplierView setActive(long id, boolean active) {
        Supplier supplier = load(id);
        if (supplier.isActive() == active) return view(supplier);
        if (active) supplier.activate(); else supplier.deactivate();
        Supplier saved = suppliers.saveAndFlush(supplier);
        audit.record(AuditEvent.of(active ? AuditAction.SUPPLIER_ACTIVATED : AuditAction.SUPPLIER_DEACTIVATED).entity(ENTITY, id));
        return view(saved);
    }

    // ---- validation ----

    private record Contact(String phone, String email) {}

    private static String code(String raw) {
        String code = raw == null ? null : raw.strip().toUpperCase(Locale.ROOT);
        if (code == null || !CODE.matcher(code).matches()) throw invalid("code");
        return code;
    }

    /** Typed with spaces or dashes ("301 234 567") → 9 digits. */
    static String pan(String raw) {
        String pan = raw == null ? "" : raw.replaceAll("[\\s-]", "");
        if (!PAN.matcher(pan).matches()) throw invalid("panVatNo");
        return pan;
    }

    private static Contact contact(String phoneRaw, String emailRaw) {
        String phone = optional(phoneRaw);
        String email = optional(emailRaw);
        if (phone != null && !PHONE.matcher(phone).matches()) throw invalid("phone");
        if (email != null && !EMAIL.matcher(email).matches()) throw invalid("email");
        return new Contact(phone, email == null ? null : email.toLowerCase(Locale.ROOT));
    }

    private static String optional(String raw) {
        return raw == null || raw.isBlank() ? null : raw.strip();
    }

    // ---- persistence helpers (as catalogue MasterSupport) ----

    private Supplier load(long id) {
        return suppliers.findById(id).orElseThrow(() -> new BusinessException(ProcurementErrors.SUPPLIER_NOT_FOUND,
                "No such supplier.", Map.of("id", String.valueOf(id))));
    }

    private static void checkVersion(Supplier supplier, Long expected) {
        if (expected == null || version(supplier) != expected) {
            throw new ObjectOptimisticLockingFailureException(Supplier.class, supplier.getId());   // → 409
        }
    }

    private static long version(Supplier supplier) {
        return supplier.getVersion();          // int → long widening
    }

    /** A unique-index race becomes 409; any other integrity failure is a bug and is rethrown (500). */
    private static Supplier saveChecked(java.util.function.Supplier<Supplier> save) {
        try {
            return save.get();
        } catch (DataIntegrityViolationException e) {
            Throwable root = e.getMostSpecificCause();
            boolean unique = e instanceof DuplicateKeyException
                    || (root instanceof SQLException sql && (sql.getErrorCode() == 2601 || sql.getErrorCode() == 2627));
            if (!unique) throw e;
            throw String.valueOf(root.getMessage()).contains("uq_supplier_pan") ? duplicatePan() : duplicateCode();
        }
    }

    private static BusinessException invalid(String field) {
        return new BusinessException(ProcurementErrors.SUPPLIER_INVALID, "The supplier's " + field + " isn't valid.",
                Map.of("field", field));
    }

    private static BusinessException duplicateCode() {
        return new BusinessException(ProcurementErrors.DUPLICATE_SUPPLIER_CODE, "Another supplier uses this code.",
                Map.of("field", "code"));
    }

    private static BusinessException duplicatePan() {
        return new BusinessException(ProcurementErrors.DUPLICATE_PAN, "Another supplier has this PAN/VAT number.",
                Map.of("field", "panVatNo"));
    }

    private static Map<String, Object> snapshot(Supplier s) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("code", s.getCode());
        map.put("name", s.getName());
        map.put("panVatNo", s.getPanVatNo());
        map.put("ddaLicenseNo", s.getDdaLicenseNo());
        map.put("phone", s.getPhone());
        map.put("email", s.getEmail());
        return map;
    }

    private static SupplierView view(Supplier s) {
        return new SupplierView(s.getId(), s.getCode(), s.getName(), s.getPanVatNo(), s.getDdaLicenseNo(), s.getAddress(),
                s.getPhone(), s.getEmail(), s.getContactPerson(), s.isActive(), version(s));
    }
}