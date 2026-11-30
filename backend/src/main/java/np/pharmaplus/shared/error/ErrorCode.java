package np.pharmaplus.shared.error;

import org.springframework.http.HttpStatus;

/**
 * A stable, machine-readable error code plus its HTTP status.
 *
 * It's an interface so each module can define its own enum without touching
 * shared code. Inventory will add, for example:
 *   enum InventoryErrors implements ErrorCode { STOCK_UNAVAILABLE(CONFLICT), BATCH_EXPIRED(...) }
 * The React app switches on code(), never on the human-readable message.
 */
public interface ErrorCode {

    String code();

    HttpStatus status();
}