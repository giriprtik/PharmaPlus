package np.pharmaplus;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point  (~ Program.cs).
 *
 * @SpringBootApplication = component scanning + auto-configuration.
 * Spring scans this package and every sub-package (np.pharmaplus.*) for
 * @Component / @Service / @Repository / @RestController classes and registers
 * them in the DI container, the way builder.Services.AddScoped<...>() does in
 * .NET, but discovered automatically instead of registered by hand.
 *
 * That is why every module (inventory, pos, hospital ...) lives UNDER this
 * package: np.pharmaplus.inventory, np.pharmaplus.pos, and so on.
 */
@SpringBootApplication
public class PharmaPlusApplication {

    public static void main(String[] args) {
        SpringApplication.run(PharmaPlusApplication.class, args);
    }
}
