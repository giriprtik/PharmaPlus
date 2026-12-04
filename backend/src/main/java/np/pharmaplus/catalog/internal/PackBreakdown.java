package np.pharmaplus.catalog.internal;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Display a base quantity in packs, largest first: 125 tablets with Box=100, Strip=10 → 1 Box, 2 Strip, 5 Tablet. */
final class PackBreakdown {

    record Pack(String name, BigDecimal baseQty) {}

    record Line(String pack, BigDecimal count) {}

    private PackBreakdown() {}

    /** @param packs active packs incl. the base pack (qty 1); quantity ≥ 0 in base units */
    static List<Line> of(BigDecimal quantity, List<Pack> packs) {
        if (quantity.signum() < 0) throw new IllegalArgumentException("negative quantity");
        List<Line> lines = new ArrayList<>();
        BigDecimal left = quantity;
        for (Pack pack : packs.stream().sorted(Comparator.comparing(Pack::baseQty).reversed()).toList()) {
            BigDecimal[] division = left.divideAndRemainder(pack.baseQty());
            if (division[0].signum() > 0) {
                lines.add(new Line(pack.name(), division[0].stripTrailingZeros()));
                left = division[1];
            }
        }
        if (left.signum() > 0) {                 // fractional rest (e.g. loose ml) stays in the smallest pack
            Pack smallest = packs.stream().min(Comparator.comparing(Pack::baseQty)).orElseThrow();
            lines.add(new Line(smallest.name(), left.divide(smallest.baseQty()).stripTrailingZeros()));
        }
        return lines;
    }

    static BigDecimal toBase(BigDecimal packCount, BigDecimal packBaseQty) {
        return packCount.multiply(packBaseQty);
    }
}