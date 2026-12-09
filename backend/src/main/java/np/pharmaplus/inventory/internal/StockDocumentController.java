package np.pharmaplus.inventory.internal;

import np.pharmaplus.inventory.api.InventoryDtos.PageView;
import np.pharmaplus.inventory.api.StockDocumentDtos.*;
import np.pharmaplus.inventory.api.StockDocumentStatus;
import np.pharmaplus.inventory.api.StockDocumentType;
import np.pharmaplus.inventory.internal.StockDocumentRules.LineInput;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Access: InventoryAccessRules (read: inventory.read READ; changes: inventory.adjust MANAGE, at this location). */
@RestController
@RequestMapping("/api/v1/inventory/locations/{locationId}/documents")
class StockDocumentController {

    private final StockDocumentService service;

    StockDocumentController(StockDocumentService service) {
        this.service = service;
    }

    @GetMapping
    PageView<StockDocumentSummary> list(@PathVariable long locationId,
                                        @RequestParam(required = false) StockDocumentType type,
                                        @RequestParam(required = false) StockDocumentStatus status,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return service.list(locationId, type, status, page, size);
    }

    @GetMapping("/{documentId}")
    StockDocumentView get(@PathVariable long locationId, @PathVariable long documentId) {
        return service.get(locationId, documentId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    StockDocumentView create(@PathVariable long locationId, @RequestBody CreateRequest body) {
        return service.create(locationId, body.type(), body.note(), lines(body.lines()));
    }

    @PutMapping("/{documentId}")
    StockDocumentView update(@PathVariable long locationId, @PathVariable long documentId,
                             @RequestBody UpdateRequest body) {
        return service.update(locationId, documentId, body.version(), body.note(), lines(body.lines()));
    }

    @PostMapping("/{documentId}/submit")
    StockDocumentView submit(@PathVariable long locationId, @PathVariable long documentId,
                             @RequestBody VersionRequest body) {
        return service.submit(locationId, documentId, body.version());
    }

    @PostMapping("/{documentId}/post")
    StockDocumentView post(@PathVariable long locationId, @PathVariable long documentId,
                           @RequestBody VersionRequest body) {
        return service.post(locationId, documentId, body.version());
    }

    @PostMapping("/{documentId}/reject")
    StockDocumentView reject(@PathVariable long locationId, @PathVariable long documentId,
                             @RequestBody RejectRequest body) {
        return service.reject(locationId, documentId, body.version(), body.reason());
    }

    @PostMapping("/{documentId}/cancel")
    StockDocumentView cancel(@PathVariable long locationId, @PathVariable long documentId,
                             @RequestBody VersionRequest body) {
        return service.cancel(locationId, documentId, body.version());
    }

    private static List<LineInput> lines(List<LineRequest> lines) {
        return lines == null ? List.of() : lines.stream().map(l -> new LineInput(l.productId(), l.batchId(),
                l.batchNo(), l.mfgDate(), l.expiryDate(), l.direction(), l.qty(), l.reason(), l.note())).toList();
    }
}