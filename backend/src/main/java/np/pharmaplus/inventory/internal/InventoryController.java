package np.pharmaplus.inventory.internal;

import np.pharmaplus.inventory.api.FefoAllocator;
import np.pharmaplus.inventory.api.InventoryDtos.BatchRow;
import np.pharmaplus.inventory.api.InventoryDtos.CardRow;
import np.pharmaplus.inventory.api.InventoryDtos.ExpiringRow;
import np.pharmaplus.inventory.api.InventoryDtos.FefoLineView;
import np.pharmaplus.inventory.api.InventoryDtos.FefoPlanView;
import np.pharmaplus.inventory.api.InventoryDtos.PageView;
import np.pharmaplus.inventory.api.InventoryDtos.StockRow;
import np.pharmaplus.inventory.api.InventoryErrors;
import np.pharmaplus.shared.domain.Qty;
import np.pharmaplus.shared.error.BusinessException;

import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Access per location: InventoryAccessRules (inventory.read, READ mode, the location's company/branch/location). */
@RestController
@RequestMapping("/api/v1/inventory/locations/{locationId}")
class InventoryController {

    private final StockQueryService queries;
    private final FefoAllocator fefo;

    InventoryController(StockQueryService queries, FefoAllocator fefo) {
        this.queries = queries;
        this.fefo = fefo;
    }

    @GetMapping("/stock")
    PageView<StockRow> stock(@PathVariable long locationId, @RequestParam(required = false) String q,
                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return queries.stock(locationId, q, page, size);
    }

    @GetMapping("/products/{productId}/batches")
    List<BatchRow> batches(@PathVariable long locationId, @PathVariable long productId) {
        return queries.batches(locationId, productId);
    }

    @GetMapping("/near-expiry")
    PageView<ExpiringRow> nearExpiry(@PathVariable long locationId,
                                     @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return queries.nearExpiry(locationId, page, size);
    }

    @GetMapping("/products/{productId}/card")
    PageView<CardRow> card(@PathVariable long locationId, @PathVariable long productId,
                           @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return queries.card(locationId, productId, page, size);
    }

    /** What a sale of qty would take right now (read only). qty must be > 0, max 3 decimals. */
    @GetMapping("/products/{productId}/fefo")
    FefoPlanView fefo(@PathVariable long locationId, @PathVariable long productId, @RequestParam BigDecimal qty) {
        var plan = fefo.plan(locationId, productId, requestedQty(qty));
        return new FefoPlanView(plan.requested().value(), plan.covered().value(), plan.complete(),
                plan.lines().stream().map(l -> new FefoLineView(l.batchId(), l.batchNo(), l.expiryDate(),
                        l.expiryState(), l.qty().value())).toList());
    }

    private static Qty requestedQty(BigDecimal raw) {
        try {
            if (raw.signum() > 0) return new Qty(raw);
        } catch (IllegalArgumentException e) {
            // too many decimals etc.: same answer as below
        }
        throw new BusinessException(InventoryErrors.INVENTORY_RULES_VIOLATED, "Quantity must be greater than zero",
                Map.of("violations", List.of("QTY_INVALID")));
    }
}
