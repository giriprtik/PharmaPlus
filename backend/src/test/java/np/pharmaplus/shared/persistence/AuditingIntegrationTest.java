package np.pharmaplus.shared.persistence;

import com.jayway.jsonpath.JsonPath;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** A real API write is stamped with the logged-in user, in the response and in the database. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditingIntegrationTest extends AbstractIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired JdbcTemplate jdbc;

    @Test
    void apiWritesAreStampedWithTheLoggedInUser() throws Exception {
        int n = SEQ.incrementAndGet();
        String body = """
                {"code":"AUD-%d","name":"Audit Test Co","panVatNo":"%d"}
                """.formatted(n, 700_000_000 + n);

        HttpResponse<String> created = http.send(asAdmin(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/v1/companies")))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());

        assertThat(created.statusCode()).isEqualTo(201);
        assertThat((String) JsonPath.read(created.body(), "$.createdBy")).isEqualTo("test.admin");
        assertThat((String) JsonPath.read(created.body(), "$.updatedBy")).isEqualTo("test.admin");
        Number id = JsonPath.read(created.body(), "$.id");
        assertThat(jdbc.queryForObject("SELECT created_by FROM company WHERE id = ?", String.class, id.longValue()))
                .isEqualTo("test.admin");
    }
}