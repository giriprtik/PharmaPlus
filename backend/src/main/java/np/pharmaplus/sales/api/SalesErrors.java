package np.pharmaplus.sales.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum SalesErrors implements ErrorCode {

    /** Details: "violations" (codes) and "lines" ({line, code}; line 0 = the whole sale), "shortages" ({line, available}). */
    SALES_RULES_VIOLATED(HttpStatus.UNPROCESSABLE_CONTENT),
    /** A supervisor approval is needed (or the token was not valid for this sale). Details: "action". */
    OVERRIDE_REQUIRED(HttpStatus.FORBIDDEN),
    /** No such invoice at this location. */
    SALES_INVOICE_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** No such credit note at this location. */
    SALES_RETURN_NOT_FOUND(HttpStatus.NOT_FOUND);

    private final HttpStatus status;

    SalesErrors(HttpStatus status) {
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