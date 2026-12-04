package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.MasterDataDtos.PageView;
import np.pharmaplus.shared.domain.BaseEntity;
import np.pharmaplus.shared.error.BusinessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

final class MasterSupport {

    static final int MAX_PAGE_SIZE = 100;
    static final Sort BY_NAME = Sort.by("name").and(Sort.by("id"));

    private static final Pattern CODE_CHARS = Pattern.compile("[A-Z0-9-]+");

    private MasterSupport() {}

    /** Normalised code, or 422 INVALID_CODE. Units allow 1 character (L, G). */
    static String code(String raw, int min, int max) {
        String code = ProductRules.normalizeCode(raw);
        if (code == null || code.length() < min || code.length() > max || !CODE_CHARS.matcher(code).matches()) {
            throw new BusinessException(CatalogErrors.INVALID_CODE,
                    "Codes use A-Z, 0-9 and '-', " + min + " to " + max + " characters.",
                    Map.of("min", String.valueOf(min), "max", String.valueOf(max)));
        }
        return code;
    }

    private static final Pattern UNIT_CODE_CHARS = Pattern.compile("[A-Z0-9_]{1,20}");

    /** Units use enum-style codes (MG_PER_ML): A–Z, 0–9, '_', 1–20. Matches ck_unit_of_measure_code. */
    static String unitCode(String raw) {
        String code = ProductRules.normalizeCode(raw);
        if (code == null || !UNIT_CODE_CHARS.matcher(code).matches()) {
            throw new BusinessException(CatalogErrors.INVALID_CODE, "Unit codes use A-Z, 0-9 and '_', 1 to 20 characters.",
                    Map.of("min", "1", "max", "20"));
        }
        return code;
    }

    private static final Pattern FIELD_CODE_CHARS = Pattern.compile("[A-Z0-9_]{2,40}");

    /** A–Z, 0–9, '_', 2–40. Matches ck_product_custom_field_code. */
    static String fieldCode(String raw) {
        String code = ProductRules.normalizeCode(raw);
        if (code == null || !FIELD_CODE_CHARS.matcher(code).matches()) {
            throw new BusinessException(CatalogErrors.INVALID_CODE, "Field codes use A-Z, 0-9 and '_', 2 to 40 characters.",
                    Map.of("min", "2", "max", "40"));
        }
        return code;
    }

    static String optional(String raw) {
        return raw == null || raw.isBlank() ? null : raw.strip();
    }

    /** Fixed sort (no client-chosen sort property → no 500 on unknown fields), size capped. */
    static Pageable page(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), BY_NAME);
    }

    static <T, R> PageView<R> view(Page<T> page, Function<T, R> mapper) {
        return new PageView<>(page.map(mapper).getContent(), page.getNumber(), page.getSize(), page.getTotalElements());
    }

    /** Compared as long: Objects.equals(Integer, Long) is always false. */
    static long version(BaseEntity entity) {
        Number version = entity.getVersion();
        return version.longValue();
    }

    static void checkVersion(BaseEntity entity, Long expected) {
        if (expected == null || version(entity) != expected) {
            throw new ObjectOptimisticLockingFailureException(entity.getClass(), entity.getId());   // → 409
        }
    }

    static BusinessException notFound(String entity, long id) {
        return new BusinessException(CatalogErrors.CATALOG_ENTRY_NOT_FOUND, "No such catalogue entry.",
                Map.of("entity", entity, "id", String.valueOf(id)));
    }

    static BusinessException duplicate(CatalogErrors error, String field) {
        return new BusinessException(error, "Another entry already uses this " + field + ".", Map.of("field", field));
    }

    static BusinessException missingReference(String field) {
        return new BusinessException(CatalogErrors.REFERENCE_NOT_FOUND, "The referenced entry doesn't exist or is inactive.",
                Map.of("field", field));
    }

    static BusinessException treeInvalid(String reason) {
        return new BusinessException(CatalogErrors.CATEGORY_TREE_INVALID, "The category tree doesn't allow this.",
                Map.of("reason", reason));
    }

    /**
     * Saves and flushes. A unique-index race (pre-check passed, another admin won) becomes 409.
     * Every other integrity failure (CHECK, FK) is a bug and is rethrown: 500 + log, never a fake conflict.
     */
    static <T> T saveChecked(Supplier<T> save) {
        try {
            return save.get();
        } catch (DataIntegrityViolationException e) {
            Throwable root = e.getMostSpecificCause();
            boolean unique = e instanceof DuplicateKeyException
                    || (root instanceof SQLException sql && (sql.getErrorCode() == 2601 || sql.getErrorCode() == 2627));
            if (!unique) throw e;
            boolean onName = String.valueOf(root.getMessage()).contains("_name");   // uq_<table>_name
            throw duplicate(onName ? CatalogErrors.DUPLICATE_NAME : CatalogErrors.DUPLICATE_CODE, onName ? "name" : "code");
        }
    }

    /** Audit before/after map; allows null values (Map.of doesn't). */
    static Map<String, Object> fields(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) map.put((String) keyValues[i], keyValues[i + 1]);
        return map;
    }
}