package np.pharmaplus.inventory.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum TransferErrors implements ErrorCode {

    /** Details: "violations", "lines" ({line, code}; line 0 = the whole document). */
    TRANSFER_RULES_VIOLATED(HttpStatus.UNPROCESSABLE_CONTENT),
    TRANSFER_NOT_FOUND(HttpStatus.NOT_FOUND),
    DISCREPANCY_NOT_FOUND(HttpStatus.NOT_FOUND),
    REQUISITION_NOT_FOUND(HttpStatus.NOT_FOUND);

    private final HttpStatus status;

    TransferErrors(HttpStatus status) {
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