package np.pharmaplus.shared.numbering;

import np.pharmaplus.shared.calendar.FiscalYear;
import np.pharmaplus.shared.error.BusinessException;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A validated number pattern, e.g. "SI-{FY_SHORT}-{SEQ}" with width 6 → "SI-82/83-000001".
 * Tokens: {SEQ} (exactly one), {FY} = "2082/83" or {FY_SHORT} = "82/83" (exactly one of them: numbers restart every
 * fiscal year, so a number without its year would repeat). Literals: A-Z 0-9 - / . only.
 */
public final class NumberPattern {

    public static final int MAX_PATTERN_LENGTH = 40;
    public static final int MAX_NUMBER_LENGTH = 50;
    public static final int MIN_WIDTH = 1;
    public static final int MAX_WIDTH = 10;

    private static final Pattern TOKEN = Pattern.compile("\\{([A-Z_]*)}");
    private static final Pattern LITERALS = Pattern.compile("[A-Z0-9./-]*");

    private final String pattern;
    private final int width;

    private NumberPattern(String pattern, int width) {
        this.pattern = pattern;
        this.width = width;
    }

    /** @throws BusinessException INVALID_PATTERN with a reason */
    public static NumberPattern parse(String pattern, int width) {
        if (pattern == null || pattern.isBlank()) throw invalid("BLANK");
        if (pattern.length() > MAX_PATTERN_LENGTH) throw invalid("TOO_LONG");
        if (width < MIN_WIDTH || width > MAX_WIDTH) throw invalid("WIDTH_OUT_OF_RANGE");

        int seq = 0;
        int fiscalYear = 0;
        Matcher tokens = TOKEN.matcher(pattern);
        while (tokens.find()) {
            switch (tokens.group(1)) {
                case "SEQ" -> seq++;
                case "FY", "FY_SHORT" -> fiscalYear++;
                default -> throw invalid("UNKNOWN_TOKEN");
            }
        }
        if (seq != 1) throw invalid("SEQ_COUNT");
        if (fiscalYear != 1) throw invalid("FISCAL_YEAR_COUNT");
        if (!LITERALS.matcher(TOKEN.matcher(pattern).replaceAll("")).matches()) throw invalid("INVALID_CHARACTERS");

        NumberPattern parsed = new NumberPattern(pattern, width);
        if (parsed.render(new FiscalYear(2099), parsed.maxSequence()).length() > MAX_NUMBER_LENGTH) {
            throw invalid("NUMBER_TOO_LONG");
        }
        return parsed;
    }

    public long maxSequence() {
        return (long) Math.pow(10, width) - 1;
    }

    public String render(FiscalYear year, long sequence) {
        if (sequence < 1 || sequence > maxSequence()) {
            throw new IllegalArgumentException("sequence " + sequence + " outside 1.." + maxSequence());
        }
        String shortYear = "%02d/%02d".formatted(year.startYear() % 100, (year.startYear() + 1) % 100);
        return pattern
                .replace("{FY_SHORT}", shortYear)
                .replace("{FY}", year.label())
                .replace("{SEQ}", ("%0" + width + "d").formatted(sequence));
    }

    public String pattern() { return pattern; }
    public int width() { return width; }

    private static BusinessException invalid(String reason) {
        return new BusinessException(NumberingErrors.INVALID_PATTERN, "The number pattern is not valid.",
                Map.of("reason", reason));
    }
}