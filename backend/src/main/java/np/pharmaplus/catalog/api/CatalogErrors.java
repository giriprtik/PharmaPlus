package np.pharmaplus.catalog.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum CatalogErrors implements ErrorCode {

    /** One or more product rules broken; details: "violations" (list of rule codes). */
    PRODUCT_RULES_VIOLATED(HttpStatus.UNPROCESSABLE_CONTENT),
    DUPLICATE_PRODUCT_CODE(HttpStatus.CONFLICT),
    /** Details: "barcode". */
    DUPLICATE_BARCODE(HttpStatus.CONFLICT),
    DUPLICATE_CODE(HttpStatus.CONFLICT),
    DUPLICATE_NAME(HttpStatus.CONFLICT),
    /** A referenced category, manufacturer, generic or unit doesn't exist or is inactive. Details: "field". */
    REFERENCE_NOT_FOUND(HttpStatus.UNPROCESSABLE_CONTENT),
    /** Category tree deeper than 3 levels, or a category under itself. */
    CATEGORY_TREE_INVALID(HttpStatus.UNPROCESSABLE_CONTENT);

    private final HttpStatus status;

    CatalogErrors(HttpStatus status) {
        this.status = status;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

	@Override
	public String code() {
		return name();
	}
}