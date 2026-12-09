package np.pharmaplus.procurement.internal;

import jakarta.validation.Valid;
import np.pharmaplus.procurement.api.SupplierDtos.CreateSupplierRequest;
import np.pharmaplus.procurement.api.SupplierDtos.PageView;
import np.pharmaplus.procurement.api.SupplierDtos.SupplierView;
import np.pharmaplus.procurement.api.SupplierDtos.UpdateSupplierRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/procurement/suppliers")
class SupplierController {

    private final SupplierService service;

    SupplierController(SupplierService service) {
        this.service = service;
    }

    @GetMapping
    PageView<SupplierView> search(@RequestParam(required = false) String q, @RequestParam(required = false) Boolean active,
                                  @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.search(q, active, page, size);
    }

    @GetMapping("/{id}")
    SupplierView get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SupplierView create(@Valid @RequestBody CreateSupplierRequest body) {
        return service.create(body);
    }

    @PutMapping("/{id}")
    SupplierView update(@PathVariable long id, @Valid @RequestBody UpdateSupplierRequest body) {
        return service.update(id, body);
    }

    @PostMapping("/{id}/activate")
    SupplierView activate(@PathVariable long id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    SupplierView deactivate(@PathVariable long id) {
        return service.deactivate(id);
    }
}