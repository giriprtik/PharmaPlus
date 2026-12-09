package np.pharmaplus.inventory.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum InventoryErrors implements ErrorCode {

    /** One or more batch/stock rules broken; details: "violations". */
    INVENTORY_RULES_VIOLATED(HttpStatus.UNPROCESSABLE_CONTENT),
    /** Not enough sellable stock; details: "available", "requested" (base units). */
    INSUFFICIENT_STOCK(HttpStatus.CONFLICT),
    /** Details: "field" (productId, locationId, batchId). */
    REFERENCE_NOT_FOUND(HttpStatus.UNPROCESSABLE_CONTENT),
    BATCH_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** No such document at this location. */
    STOCK_DOCUMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** The document's status doesn't allow that action. Details: status, target. */
    STOCK_DOCUMENT_STATE(HttpStatus.CONFLICT),
    /** Four eyes (S15): the submitter can't post or reject their own adjustment. */
    SECOND_PERSON_REQUIRED(HttpStatus.FORBIDDEN);

    private final HttpStatus status;

    InventoryErrors(HttpStatus status) { this.status = status; }

    @Override
    public HttpStatus status() { return status; }

    @Override
    public String code() {
        return name();
    }
}