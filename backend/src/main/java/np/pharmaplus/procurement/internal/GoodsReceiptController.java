package np.pharmaplus.procurement.internal;

import jakarta.validation.Valid;
import np.pharmaplus.procurement.api.GoodsReceiptDtos.*;
import np.pharmaplus.procurement.api.GoodsReceiptStatus;
import np.pharmaplus.procurement.api.PurchaseOrderDtos.VersionRequest;
import np.pharmaplus.procurement.api.SupplierDtos.PageView;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Access: ProcurementAccessRules (procurement.read / procurement.receive at the receiving location). */
@RestController
@RequestMapping("/api/v1/procurement/locations/{locationId}/receipts")
class GoodsReceiptController {

    private final GoodsReceiptService service;

    GoodsReceiptController(GoodsReceiptService service) {
        this.service = service;
    }

    @GetMapping
    PageView<ReceiptSummary> list(@PathVariable long locationId, @RequestParam(required = false) GoodsReceiptStatus status,
                                  @RequestParam(required = false) Long supplierId,
                                  @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(locationId, status, supplierId, page, size);
    }

    @GetMapping("/{receiptId}")
    ReceiptView get(@PathVariable long locationId, @PathVariable long receiptId) {
        return service.get(locationId, receiptId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ReceiptView create(@PathVariable long locationId, @Valid @RequestBody CreateReceiptRequest body) {
        return service.create(locationId, body);
    }

    @PutMapping("/{receiptId}")
    ReceiptView update(@PathVariable long locationId, @PathVariable long receiptId,
                       @Valid @RequestBody UpdateReceiptRequest body) {
        return service.update(locationId, receiptId, body);
    }

    @PostMapping("/{receiptId}/post")
    ReceiptView post(@PathVariable long locationId, @PathVariable long receiptId, @Valid @RequestBody VersionRequest body) {
        return service.post(locationId, receiptId, body.version());
    }

    @PostMapping("/{receiptId}/cancel")
    ReceiptView cancel(@PathVariable long locationId, @PathVariable long receiptId, @Valid @RequestBody VersionRequest body) {
        return service.cancel(locationId, receiptId, body.version());
    }
}