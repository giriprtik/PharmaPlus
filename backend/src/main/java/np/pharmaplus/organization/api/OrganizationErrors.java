package np.pharmaplus.organization.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Error codes specific to the organization module. Part of the API contract:
 * the React app switches on these names, so never rename or remove one.
 */
public enum OrganizationErrors implements ErrorCode {

    /** Company / branch / location code already used in its scope. */
    DUPLICATE_CODE(HttpStatus.CONFLICT),
    /** Another company already has this PAN. */
    DUPLICATE_PAN(HttpStatus.CONFLICT),
    /** Can't create or activate something under an inactive company or branch. */
    PARENT_INACTIVE(HttpStatus.UNPROCESSABLE_CONTENT),
    /** Can't deactivate a company or branch that still has active children. */
    HAS_ACTIVE_CHILDREN(HttpStatus.UNPROCESSABLE_CONTENT),
    /** Location type or state doesn't allow sales (quarantine, inactive ...). */
    SALE_NOT_ALLOWED(HttpStatus.UNPROCESSABLE_CONTENT);

    private final HttpStatus status;

    OrganizationErrors(HttpStatus status) {
        this.status = status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }
}