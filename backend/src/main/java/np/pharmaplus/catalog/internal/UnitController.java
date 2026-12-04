package np.pharmaplus.catalog.internal;

import jakarta.validation.Valid;
import np.pharmaplus.catalog.api.MasterDataDtos.CreateUnitRequest;
import np.pharmaplus.catalog.api.MasterDataDtos.UnitView;
import np.pharmaplus.catalog.api.MasterDataDtos.UpdateUnitRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/catalog/units")
class UnitController {

    private final UnitService service;

    UnitController(UnitService service) {
        this.service = service;
    }

    /** Small list: no paging. active omitted = all. */
    @GetMapping
    List<UnitView> all(@RequestParam(required = false) Boolean active) {
        return service.all(active);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    UnitView create(@Valid @RequestBody CreateUnitRequest body) {
        return service.create(body);
    }

    @PutMapping("/{id}")
    UnitView update(@PathVariable long id, @Valid @RequestBody UpdateUnitRequest body) {
        return service.update(id, body);
    }

    @PostMapping("/{id}/activate")
    UnitView activate(@PathVariable long id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    UnitView deactivate(@PathVariable long id) {
        return service.deactivate(id);
    }
}