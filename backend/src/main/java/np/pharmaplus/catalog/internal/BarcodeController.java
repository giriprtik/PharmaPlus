package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.ProductDtos.BarcodeMatch;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/catalog/barcodes")
class BarcodeController {

    private final BarcodeLookupService lookup;

    BarcodeController(BarcodeLookupService lookup) {
        this.lookup = lookup;
    }

    @GetMapping("/{code}")
    BarcodeMatch lookup(@PathVariable String code) {
        return lookup.lookup(code);
    }
}