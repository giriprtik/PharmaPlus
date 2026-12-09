package np.pharmaplus.procurement.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum ProcurementErrors implements ErrorCode {

    /** Details: "id". */
    SUPPLIER_NOT_FOUND(HttpStatus.NOT_FOUND),
    DUPLICATE_SUPPLIER_CODE(HttpStatus.CONFLICT),
    /** Another supplier has this PAN/VAT number. */
    DUPLICATE_PAN(HttpStatus.CONFLICT),
    /** A field breaks its format; details: "field" (code, panVatNo, email, phone). */
    SUPPLIER_INVALID(HttpStatus.UNPROCESSABLE_CONTENT);

    private final HttpStatus status;

    ProcurementErrors(HttpStatus status) {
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