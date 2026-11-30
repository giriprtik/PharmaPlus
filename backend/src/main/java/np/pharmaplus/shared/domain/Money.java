package np.pharmaplus.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * An amount in Nepalese Rupees, always held at 2 decimal places.
 *
 * Why a type instead of a bare BigDecimal?
 *  1. Rounding happens in ONE place (the constructor), the same way everywhere.
 *  2. BigDecimal.equals() is scale-sensitive: new BigDecimal("10.5").equals(new BigDecimal("10.50"))
 *     is FALSE. (C# decimal says they are equal.) Normalising the scale here makes
 *     Money.of("10.5").equals(Money.of("10.50")) true, which is what people expect.
 *  3. A method signature like post(Money total, Qty qty) can't mix them up.
 *
 * A record (~ C# record) is immutable: every operation returns a new Money.
 */
public record Money(BigDecimal amount) implements Comparable<Money> {

    /** Calculation rule: amounts are rounded to this many decimals. */
    public static final int SCALE = 2;
    /** Storage: every money column is DECIMAL(19,4). Room to change SCALE later without a migration. */
    public static final int COLUMN_PRECISION = 19;
    public static final int COLUMN_SCALE = 4;
    /** HALF_UP: 2.345 -> 2.35. Confirm with the accountant (questionnaire F-1) before go-live. */
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    public static final Money ZERO = new Money(BigDecimal.ZERO);

    /** Compact constructor (~ C# primary-constructor validation): runs on every creation. */
    public Money {
        Objects.requireNonNull(amount, "amount must not be null");
        amount = amount.setScale(SCALE, ROUNDING);
    }

    public static Money of(String amount)     { return new Money(new BigDecimal(amount)); }
    public static Money of(BigDecimal amount) { return new Money(amount); }
    public static Money of(long rupees)       { return new Money(BigDecimal.valueOf(rupees)); }

    public Money plus(Money other)  { return new Money(amount.add(other.amount)); }
    public Money minus(Money other) { return new Money(amount.subtract(other.amount)); }
    public Money negate()           { return new Money(amount.negate()); }

    /** Rate x quantity, rounded once at the end (line-level rounding). */
    public Money times(Qty qty) { return times(qty.value()); }
    
    public Money times(BigDecimal factor) { return new Money(amount.multiply(factor)); }

    /** 13% of 1000.00 = 130.00. movePointLeft(2) is an exact divide-by-100. */
    public Money percent(BigDecimal percent) {
        return new Money(amount.multiply(percent).movePointLeft(2));
    }

    public static Money sum(Iterable<Money> amounts) {
        BigDecimal total = BigDecimal.ZERO;
        for (Money m : amounts) total = total.add(m.amount);
        return new Money(total);
    }

    public boolean isZero()     { return amount.signum() == 0; }
    public boolean isNegative() { return amount.signum() < 0; }
    public boolean isPositive() { return amount.signum() > 0; }
    public boolean isGreaterThan(Money other) { return compareTo(other) > 0; }

    @Override
    public int compareTo(Money other) { return amount.compareTo(other.amount); }

    @Override
    public String toString() { return "NPR " + amount.toPlainString(); }
}