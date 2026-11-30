package np.pharmaplus.platform;

import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Turns Step 1's manual checks into automated ones that run on every build.
 * @SpringBootTest starts the whole app on a random port (~ WebApplicationFactory).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DatabaseSetupIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;            // the app's own connection: logged in as pp_app

    @Value("${local.server.port}")
    int port;

    @Test
    void healthEndpointIsUp() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health")).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void flywayAppliedTheBaselineMigration() {
        Integer applied = jdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE script = 'V001__baseline_audit_log.sql' AND success = 1",
                Integer.class);
        assertThat(applied).isEqualTo(1);
    }

    @Test
    void appLoginCanInsertIntoAuditLog() {
        int rows = jdbc.update("INSERT INTO audit_log(action, reason) VALUES (?, ?)", "IT_TEST", "insert allowed");
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void appLoginCannotUpdateAuditLog() {
        assertThatThrownBy(() -> jdbc.update("UPDATE audit_log SET reason = 'tampered'"))
                .rootCause()
                .hasMessageContaining("UPDATE permission was denied");
    }

    @Test
    void appLoginCannotDeleteAuditLog() {
        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_log"))
                .rootCause()
                .hasMessageContaining("DELETE permission was denied");
    }

    @Test
    void appLoginCannotChangeTheSchema() {
        // Least privilege: even if an attacker found SQL injection, they couldn't create or drop tables.
        assertThatThrownBy(() -> jdbc.execute("CREATE TABLE hacker_table (id INT)"))
                .rootCause()
                .hasMessageContaining("permission denied");
    }
}