package np.pharmaplus.shared.text;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Amounts in words, Nepali grouping (crore, lakh, thousand): "Rupees One Lakh Twenty Thousand and Fifty Paisa Only". */
public final class AmountInWords {

    private static final String[] ONES = {"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
            "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
    private static final String[] TENS = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};

    private AmountInWords() {}

    public static String rupees(BigDecimal amount) {
        if (amount == null) return null;
        BigDecimal a = amount.setScale(2, RoundingMode.HALF_UP);
        if (a.signum() < 0) throw new IllegalArgumentException("Negative amount: " + amount);
        long rupees = a.longValue();
        int paisa = a.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        StringBuilder sb = new StringBuilder("Rupees ").append(rupees == 0 ? "Zero" : words(rupees));
        if (paisa > 0) sb.append(" and ").append(belowHundred(paisa)).append(" Paisa");
        return sb.append(" Only").toString();
    }

    private static String words(long n) {
        List<String> parts = new ArrayList<>();
        long crore = n / 10_000_000;
        n %= 10_000_000;
        long lakh = n / 100_000;
        n %= 100_000;
        long thousand = n / 1_000;
        n %= 1_000;
        long hundred = n / 100;
        n %= 100;
        if (crore > 0) parts.add(words(crore) + " Crore");             // 100+ crore → "One Hundred Crore"
        if (lakh > 0) parts.add(belowHundred((int) lakh) + " Lakh");
        if (thousand > 0) parts.add(belowHundred((int) thousand) + " Thousand");
        if (hundred > 0) parts.add(ONES[(int) hundred] + " Hundred");
        if (n > 0) parts.add(belowHundred((int) n));
        return String.join(" ", parts);
    }

    private static String belowHundred(int n) {
        if (n < 20) return ONES[n];
        return TENS[n / 10] + (n % 10 > 0 ? "-" + ONES[n % 10] : "");
    }
}