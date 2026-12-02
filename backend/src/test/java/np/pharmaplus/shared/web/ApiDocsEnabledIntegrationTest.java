package np.pharmaplus.shared.web;

import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** With docs switched on (local/dev): the spec describes our API, Swagger UI loads, API keeps its strict CSP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"springdoc.api-docs.enabled=true", "springdoc.swagger-ui.enabled=true"})
class ApiDocsEnabledIntegrationTest extends AbstractIntegrationTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;

    @Test
    void specDescribesOurEndpointsAndSessionAuth() throws Exception {
        HttpResponse<String> spec = get("/v3/api-docs");

        assertThat(spec.statusCode()).isEqualTo(200);
        assertThat(spec.body())
                .contains("PharmaPlus API")
                .contains("/api/v1/companies/{companyId}/branches")
                .contains("/api/v1/auth/login")
                .contains("PP_SESSION");
    }

    @Test
    void swaggerUiLoadsWithItsOwnCsp() throws Exception {
        HttpResponse<String> page = get("/swagger-ui/index.html");

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.headers().firstValue("Content-Security-Policy")).hasValueSatisfying(
                csp -> assertThat(csp).contains("default-src 'self'"));
    }

    @Test
    void apiResponsesKeepTheStrictCsp() throws Exception {
        assertThat(get("/api/v1/auth/csrf").headers().firstValue("Content-Security-Policy")).hasValueSatisfying(
                csp -> assertThat(csp).contains("default-src 'none'"));
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}