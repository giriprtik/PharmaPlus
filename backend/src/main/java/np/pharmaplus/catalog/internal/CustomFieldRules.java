package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.CustomFieldType;
import np.pharmaplus.shared.error.BusinessException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

/** ADR-020 C20: custom-field definitions and values. Pure. */
final class CustomFieldRules {

    // value problems (per field code, in the product's 422 details "customFields")
    static final String UNKNOWN_FIELD = "UNKNOWN_FIELD";
    static final String REQUIRED = "REQUIRED";
    static final String TOO_LONG = "TOO_LONG";
    static final String NOT_A_NUMBER = "NOT_A_NUMBER";
    static final String NOT_A_BOOLEAN = "NOT_A_BOOLEAN";
    static final String NOT_A_DATE = "NOT_A_DATE";
    static final String NOT_AN_OPTION = "NOT_AN_OPTION";

    /** Added to the product's violations list when any value is wrong. */
    static final String CUSTOM_FIELD_INVALID = "CUSTOM_FIELD_INVALID";

    static final int MAX_VALUE_LENGTH = 500;
    static final int MAX_OPTIONS = 30;
    private static final BigDecimal MAX_NUMBER = new BigDecimal("1E15");
    private static final int MAX_DECIMALS = 6;

    record Definition(long id, String code, CustomFieldType type, List<String> options, boolean required) {}

    /** values: field id → canonical value; errors: field code → reason (sorted, stable for clients). */
    record Result(Map<Long, String> values, Map<String, String> errors) {}

    private static final class Invalid extends RuntimeException {
        Invalid(String reason) { super(reason, null, false, false); }
    }

    private CustomFieldRules() {}

    // ---- values ----

    static Result check(List<Definition> active, Map<String, String> submitted) {
        Map<String, Definition> byCode = new HashMap<>();
        active.forEach(d -> byCode.put(d.code(), d));
        Map<Long, String> values = new LinkedHashMap<>();
        Map<String, String> errors = new TreeMap<>();

        for (Map.Entry<String, String> entry : (submitted == null ? Map.<String, String>of() : submitted).entrySet()) {
            String code = ProductRules.normalizeCode(entry.getKey());
            Definition definition = byCode.get(code);
            if (definition == null) {
                errors.put(String.valueOf(code), UNKNOWN_FIELD);
                continue;
            }
            String raw = entry.getValue();
            if (raw == null || raw.isBlank()) continue;                       // blank = no value
            try {
                values.put(definition.id(), canonical(definition, raw.strip()));
            } catch (Invalid e) {
                errors.put(code, e.getMessage());
            }
        }
        for (Definition d : active) {
            if (d.required() && !values.containsKey(d.id()) && !errors.containsKey(d.code())) errors.put(d.code(), REQUIRED);
        }
        return new Result(values, errors);
    }

    static String canonical(Definition definition, String value) {
        if (value.length() > MAX_VALUE_LENGTH) throw new Invalid(TOO_LONG);
        return switch (definition.type()) {
            case TEXT -> value;
            case NUMBER -> number(value);
            case BOOLEAN -> {
                if (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false")) yield value.toLowerCase(Locale.ROOT);
                throw new Invalid(NOT_A_BOOLEAN);
            }
            case DATE -> {
                try {
                    yield LocalDate.parse(value).toString();                     // ISO, AD
                } catch (DateTimeParseException e) {
                    throw new Invalid(NOT_A_DATE);
                }
            }
            case SELECT -> definition.options().stream().filter(o -> o.equalsIgnoreCase(value)).findFirst()
                    .orElseThrow(() -> new Invalid(NOT_AN_OPTION));
        };
    }

    /** Bounded before toPlainString(): "1e100000000" would otherwise build a 100-million-character string. */
    private static String number(String value) {
        BigDecimal number;
        try {
            number = new BigDecimal(value).stripTrailingZeros();
        } catch (NumberFormatException e) {
            throw new Invalid(NOT_A_NUMBER);
        }
        if (number.abs().compareTo(MAX_NUMBER) >= 0 || number.scale() > MAX_DECIMALS) throw new Invalid(NOT_A_NUMBER);
        return number.signum() == 0 ? "0" : number.toPlainString();
    }

    // ---- definitions ----

    /** Trimmed options for SELECT; none for other types. */
    static List<String> options(CustomFieldType type, List<String> raw) {
        List<String> given = raw == null ? List.of() : raw;
        if (type != CustomFieldType.SELECT) {
            if (!given.isEmpty()) throw definition("OPTIONS_NOT_ALLOWED");
            return List.of();
        }
        if (given.isEmpty() || given.size() > MAX_OPTIONS) throw definition("OPTIONS_REQUIRED");
        List<String> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String option : given) {
            String o = option == null ? "" : option.strip();
            if (o.isEmpty() || o.length() > 100 || o.contains("\n") || o.contains("\r")) throw definition("OPTION_INVALID");
            if (!seen.add(o.toLowerCase(Locale.ROOT))) throw definition("DUPLICATE_OPTION");
            result.add(o);
        }
        return List.copyOf(result);
    }

    /** Products store the option text: every old option must still be there, exactly. */
    static void checkNoOptionRemoved(List<String> before, List<String> after) {
        if (!new HashSet<>(after).containsAll(before)) throw definition("OPTION_REMOVED");
    }

    private static BusinessException definition(String reason) {
        return new BusinessException(CatalogErrors.CUSTOM_FIELD_DEFINITION_INVALID, "The custom field definition isn't valid.",
                Map.of("reason", reason));
    }
}