package np.pharmaplus.procurement.internal;

import jakarta.validation.Valid;
import np.pharmaplus.procurement.api.PurchaseOrderDtos.VersionRequest;
import np.pharmaplus.procurement.api.SupplierReturnDtos.*;
import np.pharmaplus.procurement.api.SupplierReturnStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Access: ProcurementAccessRules (procurement.read / procurement.return at the receiving location). ADR-024 R9–R11. */
@RestController
@RequestMapping("/api/v1/procurement/locations/{locationId}")
class SupplierReturnController {

    private final SupplierReturnService service;

    SupplierReturnController(SupplierReturnService service) {
        this.service = service;
    }

    @GetMapping("/receipts/{receiptId}/returnable")
    ReturnableReceiptView returnable(@PathVariable long locationId, @PathVariable long receiptId) {
        return service.returnable(locationId, receiptId);
    }

    @GetMapping("/supplier-returns")
    SupplierReturnPage list(@PathVariable long locationId, @RequestParam(required = false) SupplierReturnStatus status,
                            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(locationId, status, page, size);
    }

    @GetMapping("/supplier-returns/{returnId}")
    SupplierReturnView get(@PathVariable long locationId, @PathVariable long returnId) {
        return service.get(locationId, returnId);
    }

    @PostMapping("/supplier-returns")
    @ResponseStatus(HttpStatus.CREATED)
    SupplierReturnView create(@PathVariable long locationId, @Valid @RequestBody CreateSupplierReturnRequest body) {
        return service.create(locationId, body);
    }

    @PutMapping("/supplier-returns/{returnId}")
    SupplierReturnView update(@PathVariable long locationId, @PathVariable long returnId,
                              @Valid @RequestBody UpdateSupplierReturnRequest body) {
        return service.update(locationId, returnId, body);
    }

    @PostMapping("/supplier-returns/{returnId}/post")
    SupplierReturnView post(@PathVariable long locationId, @PathVariable long returnId, @Valid @RequestBody VersionRequest body) {
        return service.post(locationId, returnId, body.version());
    }

    @PostMapping("/supplier-returns/{returnId}/cancel")
    SupplierReturnView cancel(@PathVariable long locationId, @PathVariable long returnId, @Valid @RequestBody VersionRequest body) {
        return service.cancel(locationId, returnId, body.version());
    }
}