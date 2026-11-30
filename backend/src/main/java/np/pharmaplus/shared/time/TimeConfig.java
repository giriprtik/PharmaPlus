package np.pharmaplus.shared.time;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;

/**
 * One injectable Clock  (~ TimeProvider in .NET 8).
 *
 * Never call Instant.now() or LocalDate.now() in business code. Inject Clock and
 * call clock.instant(). Tests can then pass Clock.fixed(...) to check things like
 * "batch expires tomorrow" without waiting for tomorrow.
 *
 * We STORE instants in UTC and DISPLAY them in Nepal time (UTC+05:45).
 * The Bikram Sambat (BS) calendar comes in Step 5.
 */
@Configuration
public class TimeConfig {

    public static final ZoneId NEPAL = ZoneId.of("Asia/Kathmandu");

        /**
     * Ticks in whole milliseconds: timestamp columns are DATETIME2(3). A microsecond clock would
     * return 09:25:51.213594 in responses while SQL Server stores (rounds to) 09:25:51.214.
     */
    @Bean
    public Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofMillis(1));
    }
}