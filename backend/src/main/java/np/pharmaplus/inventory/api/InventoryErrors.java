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
    BATCH_NOT_FOUND(HttpStatus.NOT_FOUND);

    private final HttpStatus status;

    InventoryErrors(HttpStatus status) { this.status = status; }

    @Override
    public HttpStatus status() { return status; }

    @Override
    public String code() {
        return name();
    }
}