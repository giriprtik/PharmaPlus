package np.pharmaplus.catalog.internal;

import jakarta.validation.Valid;
import np.pharmaplus.catalog.api.MasterDataDtos.CreateGenericRequest;
import np.pharmaplus.catalog.api.MasterDataDtos.GenericView;
import np.pharmaplus.catalog.api.MasterDataDtos.PageView;
import np.pharmaplus.catalog.api.MasterDataDtos.UpdateGenericRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/catalog/generics")
class GenericController {

    private final GenericService service;

    GenericController(GenericService service) {
        this.service = service;
    }

    @GetMapping
    PageView<GenericView> search(@RequestParam(required = false) String q,
                                 @RequestParam(required = false) Boolean active,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return service.search(q, active, page, size);
    }

    @GetMapping("/{id}")
    GenericView get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    GenericView create(@Valid @RequestBody CreateGenericRequest body) {
        return service.create(body);
    }

    @PutMapping("/{id}")
    GenericView update(@PathVariable long id, @Valid @RequestBody UpdateGenericRequest body) {
        return service.update(id, body);
    }

    @PostMapping("/{id}/activate")
    GenericView activate(@PathVariable long id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    GenericView deactivate(@PathVariable long id) {
        return service.deactivate(id);
    }
}