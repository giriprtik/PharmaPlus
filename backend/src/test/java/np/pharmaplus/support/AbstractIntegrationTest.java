package np.pharmaplus.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import java.time.Duration;

/**
 * Base class for tests that need a real SQL Server.
 *
 * Testcontainers starts a throwaway SQL Server in Docker (~ Testcontainers for .NET),
 * then runs the SAME ops/sql/00_create_database.sql you run by hand. So tests
 * exercise the real database, logins, roles and Flyway migrations, not an
 * in-memory fake that behaves differently.
 *
 * The container starts once (static block) and is shared by every test class
 * in the run. First run: ~30-60 s on an M-series Mac (Rosetta). After that it's faster.
 * Requires Docker Desktop to be running.
 */
public abstract class AbstractIntegrationTest {

    private static final String SA_PASSWORD         = "Test_Sa#2026pp";
    protected static final String MIGRATOR_PASSWORD = "Test_Migrator#2026";
    protected static final String APP_PASSWORD      = "Test_App#2026";

    @SuppressWarnings("resource") // lives for the whole test run; Testcontainers removes it afterwards
    protected static final GenericContainer<?> SQL_SERVER =
            new GenericContainer<>(DockerImageName.parse("mcr.microsoft.com/mssql/server:2022-latest"))
                    .withEnv("ACCEPT_EULA", "Y")
                    .withEnv("MSSQL_SA_PASSWORD", SA_PASSWORD)
                    .withEnv("MSSQL_PID", "Express")
                    .withExposedPorts(1433)
                    // Maven and IntelliJ run tests from the backend/ folder, so ../ops is the repo's ops folder
                    .withCopyFileToContainer(
                            MountableFile.forHostPath("../ops/sql/00_create_database.sql"),
                            "/ops/00_create_database.sql")
                    .waitingFor(Wait.forLogMessage(".*SQL Server is now ready for client connections.*", 1)
                            .withStartupTimeout(Duration.ofMinutes(3)));

    static {
        SQL_SERVER.start();
        createDatabaseAndLogins();
    }

    /** Runs the real ops script inside the container, retrying while SQL Server finishes starting. */
    private static void createDatabaseAndLogins() {
        String lastOutput = "";
        for (int attempt = 1; attempt <= 10; attempt++) {
            try {
                ExecResult result = SQL_SERVER.execInContainer(
                        "/opt/mssql-tools18/bin/sqlcmd", "-S", "localhost", "-U", "sa", "-P", SA_PASSWORD,
                        "-C", "-b", "-i", "/ops/00_create_database.sql",
                        "-v", "MIGRATOR_PASSWORD=" + MIGRATOR_PASSWORD, "APP_PASSWORD=" + APP_PASSWORD);
                if (result.getExitCode() == 0) {
                    return;
                }
                lastOutput = result.getStdout() + result.getStderr();
                Thread.sleep(3000);
            } catch (Exception e) {
                lastOutput = e.toString();
            }
        }
        throw new IllegalStateException("Could not create the PharmaPlus database in the test container:\n" + lastOutput);
    }

    protected static String jdbcUrl() {
        return "jdbc:sqlserver://" + SQL_SERVER.getHost() + ":" + SQL_SERVER.getMappedPort(1433)
                + ";databaseName=PharmaPlus;encrypt=true;trustServerCertificate=true";
    }

    /**
     * Points Spring at the container instead of localhost:1433
     * (~ overriding configuration in WebApplicationFactory).
     * Same two logins as production: the app connects as pp_app, Flyway as pp_migrator.
     */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", AbstractIntegrationTest::jdbcUrl);
        registry.add("spring.datasource.username", () -> "pp_app");
        registry.add("spring.datasource.password", () -> APP_PASSWORD);
        registry.add("spring.flyway.user", () -> "pp_migrator");
        registry.add("spring.flyway.password", () -> MIGRATOR_PASSWORD);
    }
}