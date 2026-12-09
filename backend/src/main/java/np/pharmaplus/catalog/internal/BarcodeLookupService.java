package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.CatalogErrors;
import np.pharmaplus.catalog.api.ProductDtos.BarcodeMatch;
import np.pharmaplus.shared.error.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.regex.Pattern;

/** The POS scan path. Kept apart from ProductService so it stays small and read-only. */
@Service
@Transactional(readOnly = true)
class BarcodeLookupService {

    private static final Pattern VALID = Pattern.compile("[A-Z0-9]{4,50}");   // same as ck_barcode_code

    private final BarcodeRepository barcodes;
    private final UnitOfMeasureRepository units;

    BarcodeLookupService(BarcodeRepository barcodes, UnitOfMeasureRepository units) {
        this.barcodes = barcodes;
        this.units = units;
    }

    BarcodeMatch lookup(String raw) {
        String code = ProductRules.normalizeBarcode(raw);
        if (code == null || !VALID.matcher(code).matches()) throw notFound(raw);   // scanner noise: no query
        Barcode barcode = barcodes.findWithPackAndProduct(code).orElseThrow(() -> notFound(code));

        PackUnit pack = barcode.getPack();
        Product product = pack.getProduct();
        String unitCode = units.findById(product.getBaseUnitId()).map(UnitOfMeasure::getCode).orElse(null);
        boolean saleable = product.isActive() && pack.isActive() && pack.isSellable();

        return new BarcodeMatch(code, product.getId(), product.getCode(), product.getName(), product.getLocalName(),
                product.getKind(), product.getStrengthText(), unitCode, product.isPrescriptionRequired(),
                product.getControlledClass(), product.isExpiryTracked(), product.isActive(),
                pack.getId(), pack.getName(), pack.getBaseQty(), pack.isSellable(), pack.isActive(), saleable);
    }

    private static BusinessException notFound(String barcode) {
        String shown = barcode == null ? "" : barcode.length() > 50 ? barcode.substring(0, 50) : barcode;
        return new BusinessException(CatalogErrors.BARCODE_NOT_FOUND, "No product has this barcode.", Map.of("barcode", shown));
    }
}