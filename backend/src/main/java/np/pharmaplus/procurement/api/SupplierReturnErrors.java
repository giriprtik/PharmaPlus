package np.pharmaplus.procurement.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum SupplierReturnErrors implements ErrorCode {

    /** Details: "violations" and "lines" ({line, code}; line 0 = the whole document), "shortages" ({line, available}). */
    SUPPLIER_RETURN_RULES_VIOLATED(HttpStatus.UNPROCESSABLE_CONTENT),
    SUPPLIER_RETURN_NOT_FOUND(HttpStatus.NOT_FOUND);

    private final HttpStatus status;

    SupplierReturnErrors(HttpStatus status) {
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