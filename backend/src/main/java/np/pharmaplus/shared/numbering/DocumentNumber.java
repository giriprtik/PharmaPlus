package np.pharmaplus.shared.numbering;

import np.pharmaplus.shared.calendar.FiscalYear;

/** An issued number: printed value, its sequence in the fiscal year, and the series it came from. */
public record DocumentNumber(String value, long sequence, FiscalYear fiscalYear, long seriesId) {}