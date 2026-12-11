package np.pharmaplus.inventory.internal;

import jakarta.validation.Valid;
import np.pharmaplus.inventory.api.RequisitionDtos.*;
import np.pharmaplus.inventory.api.RequisitionStatus;
import np.pharmaplus.inventory.api.TransferDtos.TransferView;
import np.pharmaplus.inventory.api.TransferDtos.VersionRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** ADR-025 T5. {locationId}: the requesting location (create/cancel) or the supplying one (fill). */
@RestController
@RequestMapping("/api/v1/inventory/locations/{locationId}/requisitions")
class RequisitionController {

    private final RequisitionService requisitions;

    RequisitionController(RequisitionService requisitions) {
        this.requisitions = requisitions;
    }

    @GetMapping
    RequisitionPage list(@PathVariable long locationId, @RequestParam(defaultValue = "MINE") String direction,
                         @RequestParam(required = false) RequisitionStatus status,
                         @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return requisitions.list(locationId, direction, status, page, size);
    }

    @GetMapping("/{id}")
    RequisitionView get(@PathVariable long locationId, @PathVariable long id) {
        return requisitions.get(locationId, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RequisitionView create(@PathVariable long locationId, @Valid @RequestBody CreateRequisitionRequest body) {
        return requisitions.create(locationId, body);
    }

    @PostMapping("/{id}/cancel")
    RequisitionView cancel(@PathVariable long locationId, @PathVariable long id, @Valid @RequestBody VersionRequest body) {
        return requisitions.cancel(locationId, id, body.version());
    }

    /** Returns the transfer draft it created (201). */
    @PostMapping("/{id}/fill")
    @ResponseStatus(HttpStatus.CREATED)
    TransferView fill(@PathVariable long locationId, @PathVariable long id, @Valid @RequestBody FillRequest body) {
        return requisitions.fill(locationId, id, body);
    }
}