package np.pharmaplus.catalog.internal;

import jakarta.validation.Valid;
import np.pharmaplus.catalog.api.MasterDataDtos.CreateManufacturerRequest;
import np.pharmaplus.catalog.api.MasterDataDtos.ManufacturerView;
import np.pharmaplus.catalog.api.MasterDataDtos.PageView;
import np.pharmaplus.catalog.api.MasterDataDtos.UpdateManufacturerRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/catalog/manufacturers")
class ManufacturerController {

    private final ManufacturerService service;

    ManufacturerController(ManufacturerService service) {
        this.service = service;
    }

    @GetMapping
    PageView<ManufacturerView> search(@RequestParam(required = false) String q,
                                      @RequestParam(required = false) Boolean active,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return service.search(q, active, page, size);
    }

    @GetMapping("/{id}")
    ManufacturerView get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ManufacturerView create(@Valid @RequestBody CreateManufacturerRequest body) {
        return service.create(body);
    }

    @PutMapping("/{id}")
    ManufacturerView update(@PathVariable long id, @Valid @RequestBody UpdateManufacturerRequest body) {
        return service.update(id, body);
    }

    @PostMapping("/{id}/activate")
    ManufacturerView activate(@PathVariable long id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    ManufacturerView deactivate(@PathVariable long id) {
        return service.deactivate(id);
    }
}