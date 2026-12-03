package np.pharmaplus.shared.calendar;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum CalendarErrors implements ErrorCode {

    /** No calendar data for that date: never guess. Details: minAd, maxAd, minBsYear, maxBsYear. */
    BS_DATE_OUT_OF_RANGE(HttpStatus.UNPROCESSABLE_CONTENT),

    /** e.g. 2082-01-32 when Baisakh 2082 has 31 days. */
    INVALID_BS_DATE(HttpStatus.UNPROCESSABLE_CONTENT);

    private final HttpStatus status;

    CalendarErrors(HttpStatus status) {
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