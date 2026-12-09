package np.pharmaplus.catalog.internal;

/**
 * Turns user input into a LIKE "contains" pattern with escape character '!'.
 * SQL Server treats %, _ and [ as wildcards; all are escaped so "50%" finds "50%", not everything.
 * '!' rather than '\' because HQL string literals give the backslash its own meaning.
 */
final class SearchText {

    static final int MAX_LENGTH = 100;

    private SearchText() {}

    /** null/blank → null (= no filter). */
    static String contains(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String text = raw.strip();
        if (text.length() > MAX_LENGTH) text = text.substring(0, MAX_LENGTH);
        return "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_").replace("[", "![") + "%";
    }
}