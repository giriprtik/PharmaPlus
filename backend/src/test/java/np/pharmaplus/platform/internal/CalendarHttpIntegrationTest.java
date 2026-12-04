package np.pharmaplus.platform.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.shared.calendar.BsCalendar;
import np.pharmaplus.shared.calendar.BsDate;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CalendarHttpIntegrationTest extends AbstractIntegrationTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired JdbcBsCalendar calendar;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void restoreSeedStatus() {   // calendar data is global: never leak a confirmed year into other tests
        jdbc.update("UPDATE dbo.bs_calendar_year SET status = 'PUBLISHED_SOURCES' WHERE bs_year = 2070");
        calendar.reload();
    }

    @Test
    void theSeededTableLoadsAndEveryDayRoundTrips() {
        assertThat(calendar.hasDataFor(2070)).isTrue();
        assertThat(calendar.hasDataFor(2090)).isTrue();
        assertThat(calendar.hasDataFor(2091)).isFalse();
        for (LocalDate d = LocalDate.parse("2013-04-14"); d.isBefore(LocalDate.parse("2034-04-14")); d = d.plusDays(1)) {
            assertThat(calendar.toAd(calendar.toBs(d))).isEqualTo(d);
        }
    }

    @Test
    void todayIsTheNepalDate() throws Exception {
        var response = asUser(request("/api/v1/calendar/today").GET());

        assertThat(response.statusCode()).isEqualTo(200);
        BsDate expected = calendar.toBs(LocalDate.now(BsCalendar.NEPAL));
        assertThat((Integer) JsonPath.read(response.body(), "$.bs.year")).isEqualTo(expected.year());
        assertThat((Integer) JsonPath.read(response.body(), "$.bs.month")).isEqualTo(expected.month());
        assertThat((Integer) JsonPath.read(response.body(), "$.bs.day")).isEqualTo(expected.day());
        assertThat((Integer) JsonPath.read(response.body(), "$.fiscalYearEnd.month")).isEqualTo(3);   // ends in Asar
    }

    @Test
    void convertsBothWaysWithTheFiscalYear() throws Exception {
        var toBs = asUser(request("/api/v1/calendar/to-bs?date=2025-07-17").GET());
        assertThat((Integer) JsonPath.read(toBs.body(), "$.bs.month")).isEqualTo(4);
        assertThat((Integer) JsonPath.read(toBs.body(), "$.bs.day")).isEqualTo(1);
        assertThat((String) JsonPath.read(toBs.body(), "$.fiscalYear")).isEqualTo("2082/83");

        var toAd = asUser(request("/api/v1/calendar/to-ad?date=2082-03-32").GET());
        assertThat((String) JsonPath.read(toAd.body(), "$.ad")).isEqualTo("2025-07-16");
        assertThat((String) JsonPath.read(toAd.body(), "$.fiscalYear")).isEqualTo("2081/82");
    }

    @Test
    void badDatesAreClientErrors() throws Exception {
        var noSuchDay = asUser(request("/api/v1/calendar/to-ad?date=2082-01-32").GET());
        assertThat(noSuchDay.statusCode()).isEqualTo(422);
        assertThat((String) JsonPath.read(noSuchDay.body(), "$.code")).isEqualTo("INVALID_BS_DATE");

        var outOfRange = asUser(request("/api/v1/calendar/to-bs?date=2000-01-01").GET());
        assertThat(outOfRange.statusCode()).isEqualTo(422);
        assertThat((String) JsonPath.read(outOfRange.body(), "$.code")).isEqualTo("BS_DATE_OUT_OF_RANGE");

        assertThat(asUser(request("/api/v1/calendar/to-ad?date=garbage").GET()).statusCode()).isBetween(400, 422);
        assertThat(asUser(request("/api/v1/calendar/to-bs?date=17-07-2025").GET()).statusCode()).isEqualTo(400);
    }

    @Test
    void monthLengthsForADatePicker() throws Exception {
        var response = asUser(request("/api/v1/calendar/years/2082/months").GET());

        List<Integer> days = JsonPath.read(response.body(), "$.days");
        assertThat(days).containsExactly(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30);
        assertThat((String) JsonPath.read(response.body(), "$.startsOn")).isEqualTo("2025-04-14");
    }

    @Test
    void readinessAndYearsAreForAdminsOnly() throws Exception {
        assertThat(asUser(request("/api/v1/calendar/readiness").GET()).statusCode()).isEqualTo(403);
        assertThat(asUser(request("/api/v1/calendar/years").GET()).statusCode()).isEqualTo(403);
        assertThat(send(asAdmin(request("/api/v1/calendar/readiness")).GET()).statusCode()).isEqualTo(200);
        assertThat(send(request("/api/v1/calendar/today").GET()).statusCode()).isEqualTo(401);
    }

    @Test
    void adminConfirmsAYear_audited_andAStaleVersionIs409() throws Exception {
        var years = send(asAdmin(request("/api/v1/calendar/years")).GET());
        int version = JsonPath.read(years.body(), "$[?(@.year == 2070)].version[0]") instanceof Integer v ? v
                : ((List<Integer>) JsonPath.read(years.body(), "$[?(@.year == 2070)].version")).get(0);

        var confirmed = send(asAdmin(json(request("/api/v1/calendar/years/2070/confirm")))
                .POST(BodyPublishers.ofString("{\"version\": %d}".formatted(version))));

        assertThat(confirmed.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(confirmed.body(), "$.status")).isEqualTo("OFFICIAL");
        assertThat(calendar.statusOf(2070).name()).isEqualTo("OFFICIAL");   // reloaded after commit
        Map<String, Object> audit = jdbc.queryForMap("""
                SELECT TOP 1 * FROM dbo.audit_log WHERE action = 'CALENDAR_YEAR_CONFIRMED' AND entity_id = '2070'
                ORDER BY id DESC""");
        assertThat(audit.get("actor_name")).isEqualTo("test.admin");

        var stale = send(asAdmin(json(request("/api/v1/calendar/years/2070/confirm")))
                .POST(BodyPublishers.ofString("{\"version\": %d}".formatted(version))));
        assertThat(stale.statusCode()).isEqualTo(409);
    }

    // ---- helpers ----

    private HttpResponse<String> asUser(HttpRequest.Builder request) throws Exception {
        String session = createSession(new PharmaUserPrincipal(0L, unique("cal.user"), "User", null,
                true, false, false, Map.of()), Map.of());
        return send(withSession(request, session));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private static HttpRequest.Builder json(HttpRequest.Builder request) {
        return request.header("Content-Type", "application/json");
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}