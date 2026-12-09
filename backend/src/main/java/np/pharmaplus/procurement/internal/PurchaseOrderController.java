package np.pharmaplus.procurement.internal;

import jakarta.validation.Valid;
import np.pharmaplus.procurement.api.PurchaseOrderDtos.*;
import np.pharmaplus.procurement.api.PurchaseOrderStatus;
import np.pharmaplus.procurement.api.SupplierDtos.PageView;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Access: ProcurementAccessRules (at the receiving location). */
@RestController
@RequestMapping("/api/v1/procurement/locations/{locationId}/orders")
class PurchaseOrderController {

    private final PurchaseOrderService service;

    PurchaseOrderController(PurchaseOrderService service) {
        this.service = service;
    }

    @GetMapping
    PageView<OrderSummary> list(@PathVariable long locationId, @RequestParam(required = false) PurchaseOrderStatus status,
                                @RequestParam(required = false) Long supplierId,
                                @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(locationId, status, supplierId, page, size);
    }

    @GetMapping("/{orderId}")
    OrderView get(@PathVariable long locationId, @PathVariable long orderId) {
        return service.get(locationId, orderId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    OrderView create(@PathVariable long locationId, @Valid @RequestBody CreateOrderRequest body) {
        return service.create(locationId, body);
    }

    @PutMapping("/{orderId}")
    OrderView update(@PathVariable long locationId, @PathVariable long orderId, @Valid @RequestBody UpdateOrderRequest body) {
        return service.update(locationId, orderId, body);
    }

    @PostMapping("/{orderId}/order")
    OrderView order(@PathVariable long locationId, @PathVariable long orderId, @Valid @RequestBody VersionRequest body) {
        return service.order(locationId, orderId, body.version());
    }

    @PostMapping("/{orderId}/cancel")
    OrderView cancel(@PathVariable long locationId, @PathVariable long orderId, @Valid @RequestBody VersionRequest body) {
        return service.cancel(locationId, orderId, body.version());
    }

    @PostMapping("/{orderId}/close")
    OrderView close(@PathVariable long locationId, @PathVariable long orderId, @Valid @RequestBody VersionRequest body) {
        return service.close(locationId, orderId, body.version());
    }
}