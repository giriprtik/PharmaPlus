package np.pharmaplus.shared.numbering;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum NumberingErrors implements ErrorCode {

    /** No series for this company/branch and document type. Details: docType. */
    SERIES_NOT_CONFIGURED(HttpStatus.UNPROCESSABLE_CONTENT),

    /** The counter passed the largest number the width allows. Details: series, fiscalYear, max. */
    SERIES_EXHAUSTED(HttpStatus.UNPROCESSABLE_CONTENT),

    /** Pattern breaks a rule. Details: reason. */
    INVALID_PATTERN(HttpStatus.UNPROCESSABLE_CONTENT),

    /** The series already issued numbers: its pattern and width can't change (6c). */
    SERIES_IN_USE(HttpStatus.CONFLICT),

    /** A series for that company/branch and type already exists (6c). */
    DUPLICATE_SERIES(HttpStatus.CONFLICT);

    private final HttpStatus status;

    NumberingErrors(HttpStatus status) {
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