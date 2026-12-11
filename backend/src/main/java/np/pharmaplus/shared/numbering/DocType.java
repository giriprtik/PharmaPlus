package np.pharmaplus.shared.numbering;

/** Documents that get a sequential number. Stored by name (ck_doc_series_doc_type): never rename one after release. */
public enum DocType {
    SALES_INVOICE,
    SALES_RETURN,          // credit note; own series until Q2 (credit-note series rules) is answered
    DELIVERY_CHALLAN,
    PURCHASE_RECEIPT,      // GRN
    PURCHASE_RETURN,
    STOCK_TRANSFER,
    STOCK_REQUISITION,      // ADR-025 T5
    STOCK_ADJUSTMENT,
    STOCK_OPENING,         // opening stock documents (ADR-021 S17)
    PURCHASE_ORDER,         // ADR-022 P6
}