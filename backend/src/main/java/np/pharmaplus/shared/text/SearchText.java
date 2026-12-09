package np.pharmaplus.shared.text;

/**
 * Turns user input into a LIKE "contains" pattern with escape character '!' — use with {@code ESCAPE '!'}.
 * SQL Server treats %, _ and [ as wildcards; all are escaped so "50%" finds "50%", not everything.
 * '!' rather than '\' because HQL string literals give the backslash its own meaning.
 */
public final class SearchText {

    public static final int MAX_LENGTH = 100;

    private SearchText() {}

    /** null/blank → null (= no filter). Longer input is cut to MAX_LENGTH. */
    public static String contains(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String text = raw.strip();
        if (text.length() > MAX_LENGTH) text = text.substring(0, MAX_LENGTH);
        return "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_").replace("[", "![") + "%";
    }
}