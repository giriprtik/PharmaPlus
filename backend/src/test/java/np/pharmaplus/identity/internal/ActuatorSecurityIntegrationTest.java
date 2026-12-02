package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** Actuator exposure and health-detail visibility (closes G2). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ActuatorSecurityIntegrationTest extends AbstractIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;

    @Test
    void anonymousHealthIsStatusOnly() throws Exception {
        HttpResponse<String> response = send(request("/actuator/health").GET());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"").doesNotContain("components");
    }

    @Test
    void userWithoutThePermissionGetsStatusOnly() throws Exception {
        String staff = sessionWith(Map.of("organization.read", Set.of(AccessScope.global())));

        HttpResponse<String> response = send(withSession(request("/actuator/health"), staff).GET());

        assertThat(response.body()).doesNotContain("components");
    }

    @Test
    void userWithHealthDetailsPermissionSeesTheDatabase() throws Exception {
        String admin = sessionWith(Map.of("system.health.details", Set.of(AccessScope.global())));

        HttpResponse<String> response = send(withSession(request("/actuator/health"), admin).GET());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("components").contains("\"db\"");
    }

    @Test
    void livenessAndReadinessArePublic() throws Exception {
        assertThat(send(request("/actuator/health/liveness").GET()).statusCode()).isEqualTo(200);
        assertThat(send(request("/actuator/health/readiness").GET()).statusCode()).isEqualTo(200);
    }

    @Test
    void otherActuatorEndpointsDoNotExist_evenForAdmin() throws Exception {
        for (String endpoint : new String[] {"/actuator/env", "/actuator/beans", "/actuator/heapdump", "/actuator/configprops"}) {
            assertThat(send(asAdmin(request(endpoint)).GET()).statusCode()).as(endpoint).isEqualTo(404);
        }
    }

    private String sessionWith(Map<String, Set<AccessScope>> permissions) {
        return createSession(new PharmaUserPrincipal(0L, "actuator" + SEQ.incrementAndGet(), "Actuator Test", null,
                true, false, false, permissions), Map.of());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}