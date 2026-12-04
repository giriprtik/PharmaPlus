package np.pharmaplus.platform.internal;

import jakarta.validation.Valid;
import np.pharmaplus.platform.api.NumberingDtos.CreateSeriesRequest;
import np.pharmaplus.platform.api.NumberingDtos.SeriesView;
import np.pharmaplus.platform.api.NumberingDtos.UpdateSeriesRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/numbering/companies/{companyId}/series")
class NumberingController {

    private final DocSeriesService service;

    NumberingController(DocSeriesService service) {
        this.service = service;
    }

    @GetMapping
    List<SeriesView> list(@PathVariable long companyId) {
        return service.list(companyId);
    }

    @GetMapping("/{seriesId}")
    SeriesView get(@PathVariable long companyId, @PathVariable long seriesId) {
        return service.get(companyId, seriesId);
    }

    @PostMapping
    ResponseEntity<SeriesView> create(@PathVariable long companyId, @Valid @RequestBody CreateSeriesRequest body) {
        SeriesView created = service.create(companyId, body);
        return ResponseEntity
                .created(URI.create("/api/v1/numbering/companies/" + companyId + "/series/" + created.id()))
                .body(created);
    }

    @PutMapping("/{seriesId}")
    SeriesView update(@PathVariable long companyId, @PathVariable long seriesId,
                      @Valid @RequestBody UpdateSeriesRequest body) {
        return service.update(companyId, seriesId, body);
    }
}