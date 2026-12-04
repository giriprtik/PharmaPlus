package np.pharmaplus.catalog.internal;

import jakarta.validation.Valid;
import np.pharmaplus.catalog.api.MasterDataDtos.CategoryView;
import np.pharmaplus.catalog.api.MasterDataDtos.CreateCategoryRequest;
import np.pharmaplus.catalog.api.MasterDataDtos.UpdateCategoryRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/catalog/categories")
class CategoryController {

    private final CategoryService service;

    CategoryController(CategoryService service) {
        this.service = service;
    }

    /** Flat list; the client builds the tree from parentId. active omitted = all. */
    @GetMapping
    List<CategoryView> all(@RequestParam(required = false) Boolean active) {
        return service.all(active);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CategoryView create(@Valid @RequestBody CreateCategoryRequest body) {
        return service.create(body);
    }

    /** Rename and/or move (parentId null = top level). */
    @PutMapping("/{id}")
    CategoryView update(@PathVariable long id, @Valid @RequestBody UpdateCategoryRequest body) {
        return service.update(id, body);
    }

    @PostMapping("/{id}/activate")
    CategoryView activate(@PathVariable long id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    CategoryView deactivate(@PathVariable long id) {
        return service.deactivate(id);
    }
}