package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.internal.ProductSpec.PackSpec;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** ADR-020 C18/C19: what an update may not change. Pure, like ProductRules; reported in the same violations list. */
final class ProductChangeRules {

    static final String CODE_IMMUTABLE = "CODE_IMMUTABLE";
    static final String BASE_UNIT_IMMUTABLE = "BASE_UNIT_IMMUTABLE";
    static final String UNKNOWN_PACK = "UNKNOWN_PACK";
    static final String PACK_MISSING = "PACK_MISSING";
    static final String PACK_QTY_IMMUTABLE = "PACK_QTY_IMMUTABLE";
    static final String BASE_PACK_CHANGED = "BASE_PACK_CHANGED";

    record StoredPack(long id, BigDecimal baseQty, boolean base) {}

    record Stored(String code, long baseUnitId, List<StoredPack> packs) {}

    private ProductChangeRules() {}

    /** Create: packs can't carry ids. */
    static List<String> forNew(ProductSpec spec) {
        return spec.packs().stream().anyMatch(p -> p.id() != null) ? List.of(UNKNOWN_PACK) : List.of();
    }

    /** @param requestedCode the code as sent (may be null = unchanged) */
    static List<String> violations(Stored stored, String requestedCode, ProductSpec spec) {
        Set<String> found = new LinkedHashSet<>();
        if (requestedCode != null && !stored.code().equals(ProductRules.normalizeCode(requestedCode))) found.add(CODE_IMMUTABLE);
        if (spec.baseUnitId() != null && spec.baseUnitId() != stored.baseUnitId()) found.add(BASE_UNIT_IMMUTABLE);

        Map<Long, StoredPack> byId = stored.packs().stream().collect(Collectors.toMap(StoredPack::id, Function.identity()));
        Set<Long> seen = new HashSet<>();
        for (PackSpec pack : spec.packs()) {
            if (pack.id() == null) {
                if (pack.base()) found.add(BASE_PACK_CHANGED);          // the base pack is the one from creation
                continue;
            }
            StoredPack was = byId.get(pack.id());
            if (was == null || !seen.add(pack.id())) {
                found.add(UNKNOWN_PACK);                              // another product's pack, or listed twice
                continue;
            }
            if (pack.baseQty() == null || pack.baseQty().compareTo(was.baseQty()) != 0) found.add(PACK_QTY_IMMUTABLE);
            if (pack.base() != was.base()) found.add(BASE_PACK_CHANGED);
        }
        if (!seen.containsAll(byId.keySet())) found.add(PACK_MISSING);
        return new ArrayList<>(found);
    }
}