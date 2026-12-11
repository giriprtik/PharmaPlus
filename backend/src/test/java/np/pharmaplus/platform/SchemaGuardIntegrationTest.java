package np.pharmaplus.platform;

import np.pharmaplus.organization.api.OrganizationLimits;
import np.pharmaplus.shared.domain.Money;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.domain.Text;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Enforces docs/code-guide/standards.md section 1 on the REAL schema, for every table,
 * including tables added in future steps. Reads SQL Server's catalog views.
 * Each failure message names the offending table/column and the rule broken.
 */
@SpringBootTest
class SchemaGuardIntegrationTest extends AbstractIntegrationTest {

    /**
     * Framework-owned tables: their schema is dictated by the library (Flyway, Spring Session),
     * not by us, so our standards don't apply. Add a table here ONLY if a framework requires its exact shape.
     */
    private static final String FRAMEWORK_TABLES_SQL =
            "('flyway_schema_history', 'SPRING_SESSION', 'SPRING_SESSION_ATTRIBUTES')";

    /** Append-only tables: no version/updated_* columns by design. Add stock_ledger etc. here when created. */
    private static final Set<String> APPEND_ONLY = Set.of("audit_log", "sales_invoice_print", "sales_return_print");

    /** Pure many-to-many link tables: only two FK columns + a composite PK (written by Hibernate as-is). */
    private static final Set<String> LINK_TABLES = Set.of("role_permission");

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void mutableTablesHaveTheBaseEntityColumns() {
        List<String> problems = new ArrayList<>();
        for (String table : ourTables()) {
            if (APPEND_ONLY.contains(table) || LINK_TABLES.contains(table)) continue;
            Map<String, Map<String, Object>> cols = columnsOf(table);
            expect(problems, table, cols, "id", "bigint", null);
            expect(problems, table, cols, "version", "int", null);
            expect(problems, table, cols, "created_at", "datetime2", 3);
            expect(problems, table, cols, "created_by", "nvarchar", 100);
            expect(problems, table, cols, "updated_at", "datetime2", 3);
            expect(problems, table, cols, "updated_by", "nvarchar", 100);
        }
        assertThat(problems).as("Mutable tables need BaseEntity columns (standards §1)").isEmpty();
    }

    @Test
    void decimalColumnsUseTheMoneyAndQtyStorageType() {
        assertThat(Money.COLUMN_PRECISION).isEqualTo(Qty.COLUMN_PRECISION);
        assertThat(Money.COLUMN_SCALE).isEqualTo(Qty.COLUMN_SCALE);

        List<Map<String, Object>> wrong = jdbc.queryForList("""
                SELECT TABLE_NAME, COLUMN_NAME, NUMERIC_PRECISION, NUMERIC_SCALE
                FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = 'dbo' AND TABLE_NAME NOT IN %s
                  AND DATA_TYPE IN ('decimal', 'numeric')
                  AND NOT (NUMERIC_PRECISION = ? AND NUMERIC_SCALE = ?)
                """.formatted(FRAMEWORK_TABLES_SQL), Money.COLUMN_PRECISION, Money.COLUMN_SCALE);
        assertThat(wrong).as("Money/Qty columns must be DECIMAL(19,4) (standards §1). "
                + "A deliberate exception (e.g. UnitCost) needs an ADR and an allow-list entry here").isEmpty();
    }

    @Test
    void noForbiddenColumnTypes() {
        List<Map<String, Object>> wrong = jdbc.queryForList("""
                SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE
                FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = 'dbo' AND TABLE_NAME NOT IN %s
                  AND DATA_TYPE IN ('float', 'real', 'money', 'smallmoney', 'datetime', 'smalldatetime', 'text', 'ntext', 'image')
                """.formatted(FRAMEWORK_TABLES_SQL));
        assertThat(wrong).as("Forbidden types (standards §1 Types)").isEmpty();
    }

    @Test
    void everyConstraintIsNamed() {
        // SQL Server auto-names look like PK__company__3213E83F...: double underscores. Ours never have them.
        List<String> autoNamed = jdbc.queryForList("""
                SELECT OBJECT_NAME(parent_object_id) + '.' + name
                FROM sys.objects
                WHERE type IN ('PK', 'UQ', 'F', 'C', 'D')
                  AND OBJECT_NAME(parent_object_id) NOT IN %s
                  AND name LIKE '%%[_][_]%%'
                """.formatted(FRAMEWORK_TABLES_SQL), String.class);
        assertThat(autoNamed).as("Every constraint must be named pk_/fk_/uq_/ck_/df_ (standards §1 Naming)").isEmpty();
    }

    @Test
    void noCascadingForeignKeys() {
        List<String> cascading = jdbc.queryForList("""
                SELECT name FROM sys.foreign_keys
                WHERE (delete_referential_action <> 0 OR update_referential_action <> 0)
                  AND OBJECT_NAME(parent_object_id) NOT IN %s
                """.formatted(FRAMEWORK_TABLES_SQL), String.class);
        assertThat(cascading).as("No ON DELETE/UPDATE CASCADE (standards §1 Rules)").isEmpty();
    }

    @Test
    void everyForeignKeyColumnIsIndexed() {
        List<String> unindexed = jdbc.queryForList("""
                SELECT OBJECT_NAME(fkc.parent_object_id) + '.' + COL_NAME(fkc.parent_object_id, fkc.parent_column_id)
                FROM sys.foreign_key_columns fkc
                WHERE NOT EXISTS (
                    SELECT 1 FROM sys.index_columns ic
                    WHERE ic.object_id = fkc.parent_object_id
                      AND ic.column_id = fkc.parent_column_id
                      AND ic.key_ordinal = 1)
                """, String.class);
        assertThat(unindexed).as("Every FK column needs an index that starts with it (standards §1 Rules)").isEmpty();
    }

    @Test
    void organizationColumnLengthsMatchOrganizationLimits() {
        List<String> problems = new ArrayList<>();
        length(problems, "company", "code", OrganizationLimits.CODE_MAX);
        length(problems, "company", "name", OrganizationLimits.COMPANY_NAME_MAX);
        length(problems, "company", "legal_name", OrganizationLimits.COMPANY_NAME_MAX);
        length(problems, "company", "pan_vat_no", OrganizationLimits.PAN_LENGTH);
        length(problems, "company", "dda_license_no", OrganizationLimits.LICENSE_MAX);
        length(problems, "company", "address", OrganizationLimits.ADDRESS_MAX);
        length(problems, "company", "phone", OrganizationLimits.PHONE_MAX);
        length(problems, "company", "email", OrganizationLimits.EMAIL_MAX);
        length(problems, "branch", "code", OrganizationLimits.CODE_MAX);
        length(problems, "branch", "name", OrganizationLimits.BRANCH_NAME_MAX);
        length(problems, "branch", "dda_license_no", OrganizationLimits.LICENSE_MAX);
        length(problems, "branch", "address", OrganizationLimits.ADDRESS_MAX);
        length(problems, "branch", "phone", OrganizationLimits.PHONE_MAX);
        length(problems, "location", "code", OrganizationLimits.CODE_MAX);
        length(problems, "location", "name", OrganizationLimits.LOCATION_NAME_MAX);
        length(problems, "location", "location_type", OrganizationLimits.LOCATION_TYPE_MAX);
        assertThat(problems).as("Column lengths must equal OrganizationLimits").isEmpty();
    }

    @Test
    void codeLimitsMatchTheSharedCodeRule() {
        // OrganizationLimits.CODE_MIN/MAX, Text.code() and the ck_*_code constraints must agree.
        Text.code("A".repeat(OrganizationLimits.CODE_MIN), "code");
        Text.code("A".repeat(OrganizationLimits.CODE_MAX), "code");
        assertThatThrownBy(() -> Text.code("A".repeat(OrganizationLimits.CODE_MIN - 1), "code"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Text.code("A".repeat(OrganizationLimits.CODE_MAX + 1), "code"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- helpers ---------------------------------------------------------------

    private List<String> ourTables() {
        return jdbc.queryForList("""
                SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
                WHERE TABLE_SCHEMA = 'dbo' AND TABLE_TYPE = 'BASE TABLE' AND TABLE_NAME NOT IN %s
                """.formatted(FRAMEWORK_TABLES_SQL), String.class);
    }

    private Map<String, Map<String, Object>> columnsOf(String table) {
        Map<String, Map<String, Object>> byName = new HashMap<>();
        jdbc.queryForList("""
                SELECT COLUMN_NAME, DATA_TYPE, CHARACTER_MAXIMUM_LENGTH, DATETIME_PRECISION, IS_NULLABLE
                FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = 'dbo' AND TABLE_NAME = ?
                """, table).forEach(row -> byName.put(((String) row.get("COLUMN_NAME")).toLowerCase(), row));
        return byName;
    }

    /** size = char length for strings, datetime precision for datetime2, null = don't check. */
    private static void expect(List<String> problems, String table, Map<String, Map<String, Object>> cols,
                               String column, String type, Integer size) {
        Map<String, Object> col = cols.get(column);
        if (col == null) { problems.add(table + "." + column + " missing"); return; }
        if (!type.equals(col.get("DATA_TYPE"))) problems.add(table + "." + column + " is " + col.get("DATA_TYPE") + ", expected " + type);
        if (!"NO".equals(col.get("IS_NULLABLE"))) problems.add(table + "." + column + " must be NOT NULL");
        if (size != null) {
            Object actual = type.startsWith("datetime") ? col.get("DATETIME_PRECISION") : col.get("CHARACTER_MAXIMUM_LENGTH");
            if (actual == null || ((Number) actual).intValue() != size) {
                problems.add(table + "." + column + " size " + actual + ", expected " + size);
            }
        }
    }

    private void length(List<String> problems, String table, String column, int expected) {
        Integer actual = jdbc.queryForObject("""
                SELECT CHARACTER_MAXIMUM_LENGTH FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = 'dbo' AND TABLE_NAME = ? AND COLUMN_NAME = ?
                """, Integer.class, table, column);
        if (actual == null || actual != expected) {
            problems.add(table + "." + column + " length " + actual + ", expected " + expected);
        }
    }
}