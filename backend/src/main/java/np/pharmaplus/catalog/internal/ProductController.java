package np.pharmaplus.catalog.internal;

import jakarta.validation.Valid;
import np.pharmaplus.catalog.api.MasterDataDtos.PageView;
import np.pharmaplus.catalog.api.ProductDtos.ProductRequest;
import np.pharmaplus.catalog.api.ProductDtos.ProductSummary;
import np.pharmaplus.catalog.api.ProductDtos.ProductView;
import np.pharmaplus.catalog.api.ProductKind;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/catalog/products")
class ProductController {

    private final ProductService service;

    ProductController(ProductService service) {
        this.service = service;
    }

    @GetMapping
    PageView<ProductSummary> search(@RequestParam(required = false) String q,
                                    @RequestParam(required = false) ProductKind kind,
                                    @RequestParam(required = false) Long categoryId,
                                    @RequestParam(required = false) Long genericId,
                                    @RequestParam(required = false) Boolean active,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return service.search(q, kind, categoryId, genericId, active, page, size);
    }

    @GetMapping("/{id}")
    ProductView get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ProductView create(@Valid @RequestBody ProductRequest body) {
        return service.create(body);
    }

    @PutMapping("/{id}")
    ProductView update(@PathVariable long id, @Valid @RequestBody ProductRequest body) {
        return service.update(id, body);
    }

    @PostMapping("/{id}/activate")
    ProductView activate(@PathVariable long id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    ProductView deactivate(@PathVariable long id) {
        return service.deactivate(id);
    }
}