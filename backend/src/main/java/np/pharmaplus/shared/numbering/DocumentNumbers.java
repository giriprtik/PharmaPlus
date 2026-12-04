package np.pharmaplus.shared.numbering;

import np.pharmaplus.shared.calendar.BsDate;

/**
 * Hands out the next gap-free document number. MUST be called inside the posting transaction: if the posting rolls
 * back, the number is returned with it. Calling it without a transaction throws (IllegalTransactionStateException).
 * Implemented in platform.internal.
 */
public interface DocumentNumbers {

    /**
     * @param branchId     the branch posting the document, or null; a branch series wins over the company series
     * @param documentDate decides the fiscal year (a document dated 2082-03-32 gets FY 2081/82's next number)
     */
    DocumentNumber next(long companyId, Long branchId, DocType type, BsDate documentDate);
}