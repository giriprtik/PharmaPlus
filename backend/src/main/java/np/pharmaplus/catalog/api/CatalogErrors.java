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
    CATEGORY_TREE_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
    /** Details: "entity", "id". */
    CATALOG_ENTRY_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Code not A–Z 0–9 '-' or wrong length; details: "min", "max". */
    INVALID_CODE(HttpStatus.UNPROCESSABLE_CONTENT),
    /** No pack has this barcode (or it isn't a valid barcode). Details: "barcode". */
    BARCODE_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** Bad custom-field definition; details: "reason" (OPTIONS_REQUIRED, OPTIONS_NOT_ALLOWED, OPTION_INVALID,
    DUPLICATE_OPTION, OPTION_REMOVED). */
    CUSTOM_FIELD_DEFINITION_INVALID(HttpStatus.UNPROCESSABLE_CONTENT);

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