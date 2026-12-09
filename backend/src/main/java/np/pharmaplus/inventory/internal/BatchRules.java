package np.pharmaplus.inventory.internal;

import np.pharmaplus.catalog.api.ProductKind;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** ADR-021 S6/S7: what a batch must look like. Pure; V018's CHECKs are the backstop. */
final class BatchRules {

    static final String BATCH_NO_REQUIRED = "BATCH_NO_REQUIRED";
    static final String BATCH_NO_INVALID = "BATCH_NO_INVALID";
    static final String EXPIRY_REQUIRED = "EXPIRY_REQUIRED";
    static final String EXPIRY_NOT_TRACKED = "EXPIRY_NOT_TRACKED";
    static final String DATES_OUT_OF_ORDER = "DATES_OUT_OF_ORDER";
    static final String EXPIRY_MISMATCH = "EXPIRY_MISMATCH";
    static final String BATCH_NO_RESERVED = "BATCH_NO_RESERVED";
    private static final String AUTO_PREFIX = "AUTO-";

    /** Same as ck_batch_batch_no: A-Z 0-9 - / . with at least one letter or digit, 1-30. */
    private static final Pattern BATCH_NO = Pattern.compile("(?=.*[A-Z0-9])[A-Z0-9/.\\-]{1,30}");

    /** What the product says about batches (from the catalogue). */
    record ProductFacts(ProductKind kind, boolean expiryTracked) {}

    /** A batch as received. batchNo null/blank = "none on the bill". */
    record BatchInput(String batchNo, LocalDate mfgDate, LocalDate expiryDate) {}

    private BatchRules() {}

    /** Trim, remove inner spaces, upper-case; blank → null. Suppliers print "AB 123" and mean "AB123". */
    static String normalizeBatchNo(String raw) {
        if (raw == null) return null;
        String value = raw.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        return value.isEmpty() ? null : value;
    }

    /** S7: medicines need the supplier's number; other kinds may receive an automatic one. */
    static boolean needsSupplierBatchNo(ProductKind kind) {
        return kind == ProductKind.MEDICINE;
    }

    /**
     * Violations for a new or reused batch.
     * @param existingExpiry the stored expiry when this product already has this batch number (reuse), else null
     * @param batchExists whether the batch number already exists for the product
     */
    static List<String> violations(ProductFacts product, BatchInput input, boolean batchExists, LocalDate existingExpiry) {
        List<String> found = new ArrayList<>();
        String batchNo = normalizeBatchNo(input.batchNo());

        if (batchNo == null) {
            if (needsSupplierBatchNo(product.kind())) found.add(BATCH_NO_REQUIRED);
        } else if (!BATCH_NO.matcher(batchNo).matches()) {
            found.add(BATCH_NO_INVALID);
        } else if (!batchExists && batchNo.startsWith(AUTO_PREFIX)) {
            // S7: AUTO-yyyyMMdd-n belongs to the system; a typed one for a NEW batch would collide with the next auto number
            found.add(BATCH_NO_RESERVED);
        }

        if (product.expiryTracked() && input.expiryDate() == null) found.add(EXPIRY_REQUIRED);
        if (!product.expiryTracked() && input.expiryDate() != null) found.add(EXPIRY_NOT_TRACKED);
        if (input.mfgDate() != null && input.expiryDate() != null && !input.mfgDate().isBefore(input.expiryDate())) {
            found.add(DATES_OUT_OF_ORDER);
        }
        // S6: the same batch number with another expiry is a data-entry error
        if (batchExists && !java.util.Objects.equals(existingExpiry, input.expiryDate())) found.add(EXPIRY_MISMATCH);
        return found;
    }
}