package np.pharmaplus.support;

import com.jayway.jsonpath.JsonPath;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Creates companies, branches and locations over the real API as an admin (F-T1).
 * Usage in an integration test:
 *   private OrganizationTestData org() { return new OrganizationTestData(port, this::asAdmin); }
 * "PAN collisions with other test classes are retried with the next number."
 */
public final class OrganizationTestData {

    private static final AtomicLong PAN = new AtomicLong(800_000_000);
    private static final String COMPANIES = "/api/v1/companies";

    private final HttpClient http = HttpClient.newHttpClient();
    private final int port;
    private final UnaryOperator<HttpRequest.Builder> asAdmin;

    public OrganizationTestData(int port, UnaryOperator<HttpRequest.Builder> asAdmin) {
        this.port = port;
        this.asAdmin = asAdmin;
    }

    /** Retries on DUPLICATE_PAN: other test classes generate PANs too, so any fixed range can collide. */
    public long createCompany() throws Exception {
        for (int attempt = 0; attempt < 50; attempt++) {
            HttpResponse<String> res = post(COMPANIES, """
                    {"code": "%s", "name": "Test Company", "panVatNo": "%s"}
                    """.formatted(AbstractIntegrationTest.unique("FXC-"), PAN.incrementAndGet()));
            if (res.statusCode() == 201) {
                return ((Number) JsonPath.read(res.body(), "$.id")).longValue();
            }
            assertThat(res.body()).as("only a PAN collision may be retried").contains("DUPLICATE_PAN");
        }
        throw new IllegalStateException("No free PAN after 50 attempts");
    }

    public long createBranch(long companyId) throws Exception {
        return created(COMPANIES + "/" + companyId + "/branches", """
                {"code": "%s", "name": "Test Branch"}
                """.formatted(AbstractIntegrationTest.unique("FXB-")));
    }

    public long createLocation(long companyId, long branchId, String type, boolean allowsSale) throws Exception {
        return created(COMPANIES + "/" + companyId + "/branches/" + branchId + "/locations", """
                {"code": "%s", "name": "Test Location", "type": "%s", "allowsSale": %s}
                """.formatted(AbstractIntegrationTest.unique("FXL-"), type, allowsSale));
    }

    private long created(String path, String json) throws Exception {
        HttpResponse<String> res = post(path, json);
        assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
        return ((Number) JsonPath.read(res.body(), "$.id")).longValue();
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        HttpRequest request = asAdmin.apply(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}