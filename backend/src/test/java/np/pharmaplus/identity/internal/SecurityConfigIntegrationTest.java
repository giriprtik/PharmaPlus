package np.pharmaplus.identity.internal;

import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.web.http.CookieSerializer;
import com.jayway.jsonpath.JsonPath;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The security rules, end to end over real HTTP and real SQL Server sessions. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityConfigIntegrationTest extends AbstractIntegrationTest {

    private static final String SOME_COMPANY = "/api/v1/companies/999999999";

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired SessionRepository<? extends Session> sessions;
    @Autowired SessionPolicyProperties policy;
    @Autowired CookieSerializer cookieSerializer;

    @Test
    void anonymousApiRequestIs401_andCreatesNoSession() throws Exception {
        HttpResponse<String> response = send(request(SOME_COMPANY).GET());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().allValues("Set-Cookie")).noneMatch(c -> c.startsWith("PP_SESSION="));
    }

    @Test
    void healthIsPublic() throws Exception {
        assertThat(send(request("/actuator/health").GET()).statusCode()).isEqualTo(200);
    }

    @Test
    void loggedInRequestReachesTheApi() throws Exception {
        assertThat(send(asAdmin(request(SOME_COMPANY)).GET()).statusCode()).isEqualTo(404);   // past security
    }

    @Test
    void writeWithoutCsrfTokenIs403() throws Exception {
        HttpResponse<String> response = send(request("/api/v1/companies")
                .header("Cookie", sessionCookie(adminSession()))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}")));

        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void writeWithCsrfTokenReachesValidation() throws Exception {
        HttpResponse<String> response = send(asAdmin(request("/api/v1/companies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}")));

        assertThat(response.statusCode()).isEqualTo(400);   // CSRF passed; empty body fails validation
    }

    @Test
    void sessionOlderThanMaxAgeIsRejected_andDeleted() throws Exception {
        Instant loggedIn = Instant.now().minus(policy.sessionMaxAge()).minusSeconds(60);
        String id = createSession(testAdmin(), Map.of(AbsoluteSessionTimeoutFilter.AUTHENTICATED_AT, loggedIn));

        HttpResponse<String> response = send(withSession(request(SOME_COMPANY), id).GET());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat((Object) sessions.findById(id)).isNull();
    }

    @Test
    void timeoutsComeFromConfiguration() {
        assertThat(sessions.createSession().getMaxInactiveInterval()).isEqualTo(Duration.ofMinutes(10));
        assertThat(policy.sessionMaxAge()).isEqualTo(Duration.ofHours(24));
    }

    @Test
    void sessionCookieIsHttpOnlySecureAndSameSiteStrict() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        cookieSerializer.writeCookieValue(
                new CookieSerializer.CookieValue(new MockHttpServletRequest(), response, "abc"));

        assertThat(response.getHeader("Set-Cookie"))
                .startsWith("PP_SESSION=").contains("HttpOnly").contains("Secure").contains("SameSite=Strict");
    }

    @Test
    void securityHeadersAreOnEveryResponse() throws Exception {
        HttpResponse<String> response = send(request(SOME_COMPANY).GET());

        assertThat(response.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
        assertThat(response.headers().firstValue("X-Frame-Options")).hasValue("DENY");
        assertThat(response.headers().firstValue("Content-Security-Policy")).hasValueSatisfying(
                v -> assertThat(v).contains("default-src 'none'"));
        assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(
                v -> assertThat(v).contains("no-store"));
    }

    @Test
    void unauthenticatedIsProblemJsonWithCode() throws Exception {
        HttpResponse<String> response = send(request(SOME_COMPANY).GET());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                v -> assertThat(v).startsWith("application/problem+json"));
        assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void missingCsrfIsProblemJsonWithItsOwnCode() throws Exception {
        HttpResponse<String> response = send(request("/api/v1/companies")
                .header("Cookie", sessionCookie(adminSession()))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}")));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo("CSRF_TOKEN_INVALID");
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}