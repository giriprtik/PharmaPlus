package np.pharmaplus.inventory.internal;

import jakarta.validation.Valid;
import np.pharmaplus.inventory.api.TransferDtos.*;
import np.pharmaplus.inventory.api.TransferStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** ADR-025. {locationId} is where the user acts: the source for drafts/post/dispatch, the destination for receive. */
@RestController
@RequestMapping("/api/v1/inventory/locations/{locationId}")
class TransferController {

    private final StockTransferService transfers;
    private final TransferDiscrepancyService discrepancies;

    TransferController(StockTransferService transfers, TransferDiscrepancyService discrepancies) {
        this.transfers = transfers;
        this.discrepancies = discrepancies;
    }

    @GetMapping("/transfers")
    TransferPage list(@PathVariable long locationId, @RequestParam(defaultValue = "OUT") String direction,
                      @RequestParam(required = false) TransferStatus status,
                      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return transfers.list(locationId, direction, status, page, size);
    }

    @GetMapping("/transfers/{id}")
    TransferView get(@PathVariable long locationId, @PathVariable long id) {
        return transfers.get(locationId, id);
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    TransferView create(@PathVariable long locationId, @Valid @RequestBody CreateTransferRequest body) {
        return transfers.create(locationId, body);
    }

    @PutMapping("/transfers/{id}")
    TransferView update(@PathVariable long locationId, @PathVariable long id, @Valid @RequestBody UpdateTransferRequest body) {
        return transfers.update(locationId, id, body);
    }

    @PostMapping("/transfers/{id}/post")
    TransferView post(@PathVariable long locationId, @PathVariable long id, @Valid @RequestBody VersionRequest body) {
        return transfers.post(locationId, id, body.version());
    }

    @PostMapping("/transfers/{id}/dispatch")
    TransferView dispatch(@PathVariable long locationId, @PathVariable long id, @Valid @RequestBody VersionRequest body) {
        return transfers.dispatch(locationId, id, body.version());
    }

    @PostMapping("/transfers/{id}/cancel")
    TransferView cancel(@PathVariable long locationId, @PathVariable long id, @Valid @RequestBody VersionRequest body) {
        return transfers.cancel(locationId, id, body.version());
    }

    @PostMapping("/transfers/{id}/receive")
    TransferView receive(@PathVariable long locationId, @PathVariable long id, @Valid @RequestBody ReceiveRequest body) {
        return transfers.receive(locationId, id, body);
    }

    @GetMapping("/discrepancies")
    List<DiscrepancyView> discrepancies(@PathVariable long locationId, @RequestParam(defaultValue = "true") boolean open) {
        return discrepancies.list(locationId, open);
    }

    @GetMapping("/discrepancies/{id}")
    DiscrepancyView discrepancy(@PathVariable long locationId, @PathVariable long id) {
        return discrepancies.get(locationId, id);
    }

    @PostMapping("/discrepancies/{id}/propose")
    DiscrepancyView propose(@PathVariable long locationId, @PathVariable long id, @Valid @RequestBody ProposeRequest body) {
        return discrepancies.propose(locationId, id, body);
    }

    @PostMapping("/discrepancies/{id}/confirm")
    DiscrepancyView confirm(@PathVariable long locationId, @PathVariable long id, @Valid @RequestBody ConfirmRequest body) {
        return discrepancies.confirm(locationId, id, body);
    }

    @GetMapping("/peer-locations")
    List<np.pharmaplus.inventory.api.InventoryDtos.LocationOption> peers(@PathVariable long locationId) {
        return transfers.peers(locationId);
    }
}