package np.pharmaplus.shared.error;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the JSON the React app will actually receive for each kind of error.
 * A tiny controller, defined only in this test, throws each kind of exception.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(ErrorHandlingIntegrationTest.ErrorDemoController.class)
class ErrorHandlingIntegrationTest extends AbstractIntegrationTest {

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void businessRuleViolationBecomes422WithCode() throws Exception {
        HttpResponse<String> res = get("/test/errors/business");

        assertThat(res.statusCode()).isEqualTo(422);
        assertThat(res.headers().firstValue("Content-Type")).hasValueSatisfying(
                ct -> assertThat(ct).startsWith("application/problem+json"));
        assertThat(res.body())
                .contains("BUSINESS_RULE_VIOLATION")
                .contains("Credit limit exceeded")
                .contains("50000.00");
    }

    @Test
    void notFoundBecomes404() throws Exception {
        HttpResponse<String> res = get("/test/errors/missing");

        assertThat(res.statusCode()).isEqualTo(404);
        assertThat(res.body()).contains("NOT_FOUND").contains("Product 42 was not found");
    }

    @Test
    void invalidBodyBecomes400ListingEveryBadField() throws Exception {
        HttpResponse<String> res = http.send(
                asAdmin(HttpRequest.newBuilder(uri("/test/errors/validate")))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"\",\"qty\":0}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(res.statusCode()).isEqualTo(400);
        assertThat(res.body())
                .contains("VALIDATION_FAILED")
                .contains("\"name\"")
                .contains("\"qty\"");
    }

    @Test
    void unexpectedErrorBecomes500WithoutLeakingDetails() throws Exception {
        HttpResponse<String> res = get("/test/errors/boom");

        assertThat(res.statusCode()).isEqualTo(500);
        assertThat(res.body())
                .contains("INTERNAL_ERROR")
                .doesNotContain("secret internal detail")
                .doesNotContain("IllegalStateException");
    }

    // ---- helpers -------------------------------------------------------------

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(asAdmin(HttpRequest.newBuilder(uri(path))).build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    // ---- test-only controller ------------------------------------------------

    @RestController
    @RequestMapping("/test/errors")
    static class ErrorDemoController {

        record CreateThing(@NotBlank String name, @Positive int qty) { }

        @GetMapping("/business")
        void business() {
            throw new BusinessException(CommonErrors.BUSINESS_RULE_VIOLATION,
                    "Credit limit exceeded", Map.of("limit", "50000.00"));
        }

        @GetMapping("/missing")
        void missing() {
            throw BusinessException.notFound("Product", 42);
        }

        @PostMapping("/validate")
        String validate(@Valid @RequestBody CreateThing body) {
            return "ok";
        }

        @GetMapping("/boom")
        void boom() {
            throw new IllegalStateException("secret internal detail");
        }
    }
}