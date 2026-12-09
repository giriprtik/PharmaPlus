package np.pharmaplus.inventory.internal;

import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.inventory.api.InventoryDtos.LocationOption;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The location picker for stock screens. Only what the caller's inventory.read covers (InventoryAccessRules). */
@RestController
class InventoryLocationsController {

    private final StockQueryService queries;

    InventoryLocationsController(StockQueryService queries) {
        this.queries = queries;
    }

    @GetMapping("/api/v1/inventory/locations")
    List<LocationOption> locations(@AuthenticationPrincipal PharmaUserPrincipal principal) {
        return queries.locations(principal.scopesFor(InventoryAccessRules.READ));
    }
}