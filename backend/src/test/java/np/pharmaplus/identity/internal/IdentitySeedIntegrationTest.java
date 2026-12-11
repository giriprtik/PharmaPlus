package np.pharmaplus.identity.internal;

import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Guards the seeded roles/permissions across ALL migrations (V004, V006, and every future one). */
@SpringBootTest
class IdentitySeedIntegrationTest extends AbstractIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    private List<String> permissionsOf(String role) {
        return jdbc.queryForList("""
                SELECT p.code FROM dbo.role_permission rp
                JOIN dbo.role r ON r.id = rp.role_id
                JOIN dbo.permission p ON p.id = rp.permission_id
                WHERE r.code = ? ORDER BY p.code""", String.class, role);
    }

    private List<String> allPermissions() {
        return jdbc.queryForList("SELECT code FROM dbo.permission ORDER BY code", String.class);
    }

    @Test
    void systemAdminHoldsEveryPermission_includingFutureOnes() {
        assertThat(permissionsOf("SYSTEM_ADMIN")).containsExactlyElementsOf(allPermissions());
    }

    @Test
    void ownerHoldsEverythingExceptHealthDetails() {
        assertThat(permissionsOf("OWNER"))
                .containsExactlyElementsOf(allPermissions().stream().filter(p -> !p.equals("system.health.details")).toList());
    }

    @Test
    void cashierReadsOrganizationAndCatalogueAndSells() {
        assertThat(permissionsOf("CASHIER")).containsExactly("catalog.read", "inventory.read", "organization.read", "sales.read", "sales.return", "sales.sell");
    }

    @Test
    void overridesBelongToSupervisorsNotCashiersOrStaff() {
        assertThat(permissionsOf("SYSTEM_ADMIN")).contains("sales.override");
        assertThat(permissionsOf("OWNER")).contains("sales.override");
        assertThat(permissionsOf("BRANCH_MANAGER")).contains("sales.override");
        assertThat(permissionsOf("CASHIER")).doesNotContain("sales.override");
        assertThat(permissionsOf("STAFF")).doesNotContain("sales.override");
    }
}