package np.pharmaplus.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * A stock quantity in the product's BASE unit (tablet, ml, piece), never negative,
 * at most 3 decimal places (e.g. 2.5 ml).
 *
 * Unlike Money, Qty never rounds silently: 1.2345 tablets is a bug, so it throws.
 * Direction (in or out of stock) is not stored in the sign; the ledger has
 * separate qty_in / qty_out columns. So a negative Qty is always an error.
 */
public record Qty(BigDecimal value) implements Comparable<Qty> {

    /** Validation rule: at most this many decimals. */
    public static final int SCALE = 3;
    /** Storage: every quantity column is DECIMAL(19,4). */
    public static final int COLUMN_PRECISION = 19;
    public static final int COLUMN_SCALE = 4;
    public static final Qty ZERO = new Qty(BigDecimal.ZERO);

    public Qty {
        Objects.requireNonNull(value, "value must not be null");
        if (value.signum() < 0) {
            throw new IllegalArgumentException("Quantity cannot be negative: " + value.toPlainString());
        }
        try {
            value = value.setScale(SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(
                    "Quantity has more than " + SCALE + " decimal places: " + value.toPlainString(), e);
        }
    }

    public static Qty of(String value)     { return new Qty(new BigDecimal(value)); }
    public static Qty of(BigDecimal value) { return new Qty(value); }
    public static Qty of(long value)       { return new Qty(BigDecimal.valueOf(value)); }

    public Qty plus(Qty other) { return new Qty(value.add(other.value)); }

    /** Throws if the result would be negative: you cannot take out more than you have. */
    public Qty minus(Qty other) { return new Qty(value.subtract(other.value)); }

    /** Pack conversion: 2 strips x 10 tablets per strip = 20 tablets. */
    public Qty times(BigDecimal factor) { return new Qty(value.multiply(factor)); }

    public Qty min(Qty other) { return compareTo(other) <= 0 ? this : other; }

    public boolean isZero()                 { return value.signum() == 0; }
    public boolean isGreaterThan(Qty other) { return compareTo(other) > 0; }
    public boolean isLessThan(Qty other)    { return compareTo(other) < 0; }
    public boolean isPositive() { return value.signum() > 0; }

    @Override
    public int compareTo(Qty other) { return value.compareTo(other.value); }

    @Override
    public String toString() { return value.stripTrailingZeros().toPlainString(); }
}