package np.pharmaplus.catalog.internal;

import jakarta.validation.Valid;
import np.pharmaplus.catalog.api.CustomFieldDtos.CreateCustomFieldRequest;
import np.pharmaplus.catalog.api.CustomFieldDtos.CustomFieldView;
import np.pharmaplus.catalog.api.CustomFieldDtos.UpdateCustomFieldRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/catalog/custom-fields")
class CustomFieldController {

    private final CustomFieldService service;

    CustomFieldController(CustomFieldService service) {
        this.service = service;
    }

    /** Small list, in display order (sortOrder, name). active omitted = all. */
    @GetMapping
    List<CustomFieldView> all(@RequestParam(required = false) Boolean active) {
        return service.all(active);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CustomFieldView create(@Valid @RequestBody CreateCustomFieldRequest body) {
        return service.create(body);
    }

    /** Name, options (grow-only), required, sort order. Code and type never change. */
    @PutMapping("/{id}")
    CustomFieldView update(@PathVariable long id, @Valid @RequestBody UpdateCustomFieldRequest body) {
        return service.update(id, body);
    }

    @PostMapping("/{id}/activate")
    CustomFieldView activate(@PathVariable long id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    CustomFieldView deactivate(@PathVariable long id) {
        return service.deactivate(id);
    }
}