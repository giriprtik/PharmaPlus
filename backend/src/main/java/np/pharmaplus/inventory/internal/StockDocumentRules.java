package np.pharmaplus.inventory.internal;

import np.pharmaplus.inventory.api.AdjustmentReason;
import np.pharmaplus.inventory.api.Direction;
import np.pharmaplus.inventory.api.MovementType;
import np.pharmaplus.inventory.api.StockDocumentStatus;
import np.pharmaplus.inventory.api.StockDocumentType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static np.pharmaplus.inventory.api.StockDocumentStatus.*;

/** ADR-021 S14–S17, without the database. Line numbers are 1-based; 0 = the document itself. */
final class StockDocumentRules {

    static final int MAX_LINES = 500;
    static final int MAX_NOTE = 200;

    static final String NO_LINES = "NO_LINES";
    static final String TOO_MANY_LINES = "TOO_MANY_LINES";
    static final String PRODUCT_REQUIRED = "PRODUCT_REQUIRED";
    static final String DIRECTION_REQUIRED = "DIRECTION_REQUIRED";
    static final String QTY_REQUIRED = "QTY_REQUIRED";
    static final String QTY_INVALID = "QTY_INVALID";
    static final String OPENING_MUST_BE_IN = "OPENING_MUST_BE_IN";
    static final String OPENING_HAS_NO_REASON = "OPENING_HAS_NO_REASON";
    static final String OPENING_USES_BATCH_NO = "OPENING_USES_BATCH_NO";
    static final String ADJUSTMENT_NEEDS_BATCH = "ADJUSTMENT_NEEDS_BATCH";
    static final String ADJUSTMENT_HAS_NO_BATCH_DETAILS = "ADJUSTMENT_HAS_NO_BATCH_DETAILS";
    static final String REASON_REQUIRED = "REASON_REQUIRED";
    static final String REASON_DIRECTION_MISMATCH = "REASON_DIRECTION_MISMATCH";
    static final String NOTE_REQUIRED = "NOTE_REQUIRED";
    static final String NOTE_TOO_LONG = "NOTE_TOO_LONG";
    static final String DUPLICATE_LINE = "DUPLICATE_LINE";

    record Violation(int line, String code) {}

    /** batchId: adjustments (existing batch). batchNo/mfg/expiry: opening (new or existing batch, BatchRules decide). */
    record LineInput(Long productId, Long batchId, String batchNo, LocalDate mfgDate, LocalDate expiryDate,
                     Direction direction, BigDecimal qty, AdjustmentReason reason, String note) {}

    private StockDocumentRules() {}

    static List<Violation> violations(StockDocumentType type, List<LineInput> lines) {
        List<Violation> out = new ArrayList<>();
        if (lines == null || lines.isEmpty()) {
            out.add(new Violation(0, NO_LINES));
            return out;
        }
        if (lines.size() > MAX_LINES) out.add(new Violation(0, TOO_MANY_LINES));
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < lines.size(); i++) {
            int n = i + 1;
            LineInput l = lines.get(i);
            for (String code : lineViolations(type, l)) out.add(new Violation(n, code));
            String key = duplicateKey(type, l);
            if (key != null && !seen.add(key)) out.add(new Violation(n, DUPLICATE_LINE));
        }
        return out;
    }

    static List<String> lineViolations(StockDocumentType type, LineInput l) {
        List<String> out = new ArrayList<>();
        if (l.productId() == null) out.add(PRODUCT_REQUIRED);
        if (l.direction() == null) out.add(DIRECTION_REQUIRED);
        if (l.qty() == null || l.qty().signum() <= 0) out.add(QTY_REQUIRED);
        else if (l.qty().stripTrailingZeros().scale() > 3) out.add(QTY_INVALID);
        if (l.note() != null && l.note().strip().length() > MAX_NOTE) out.add(NOTE_TOO_LONG);

        if (type == StockDocumentType.OPENING) {
            if (l.direction() != null && l.direction() != Direction.IN) out.add(OPENING_MUST_BE_IN);
            if (l.reason() != null) out.add(OPENING_HAS_NO_REASON);
            if (l.batchId() != null) out.add(OPENING_USES_BATCH_NO);
        } else {
            if (l.batchId() == null) out.add(ADJUSTMENT_NEEDS_BATCH);
            if (l.batchNo() != null || l.mfgDate() != null || l.expiryDate() != null) out.add(ADJUSTMENT_HAS_NO_BATCH_DETAILS);
            if (l.reason() == null) out.add(REASON_REQUIRED);
            else {
                if (l.direction() != null && !l.reason().allows(l.direction())) out.add(REASON_DIRECTION_MISMATCH);
                if (l.reason().needsNote() && (l.note() == null || l.note().isBlank())) out.add(NOTE_REQUIRED);
            }
        }
        return out;
    }

    /** Same batch twice in one document is almost always a typing mistake: one line per batch (and direction). */
    private static String duplicateKey(StockDocumentType type, LineInput l) {
        if (type == StockDocumentType.OPENING) {
            if (l.productId() == null || l.batchNo() == null || l.batchNo().isBlank()) return null;   // auto batches
            return l.productId() + "|" + BatchRules.normalizeBatchNo(l.batchNo()).toUpperCase(Locale.ROOT);
        }
        return l.batchId() == null ? null : l.batchId() + "|" + l.direction();
    }

    static boolean canMove(StockDocumentType type, StockDocumentStatus from, StockDocumentStatus to) {
        return switch (from) {
            case DRAFT -> to == CANCELLED || to == (type == StockDocumentType.ADJUSTMENT ? SUBMITTED : POSTED);
            case SUBMITTED -> to == POSTED || to == REJECTED || to == CANCELLED;
            default -> false;
        };
    }

    /** S15. Usernames compare case-insensitively (as in the database collation). */
    static boolean isSecondPerson(String submittedBy, String approver) {
        return submittedBy != null && approver != null && !submittedBy.equalsIgnoreCase(approver);
    }

    static MovementType movement(StockDocumentType type, Direction direction) {
        if (type == StockDocumentType.OPENING) return MovementType.OPENING;
        return direction == Direction.IN ? MovementType.ADJUSTMENT_IN : MovementType.ADJUSTMENT_OUT;
    }
}