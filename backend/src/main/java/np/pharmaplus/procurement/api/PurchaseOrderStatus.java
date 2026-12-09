package np.pharmaplus.procurement.api;

/** ADR-022 P6. PARTIAL/RECEIVED are set by goods receipts only. */
public enum PurchaseOrderStatus {
    DRAFT, ORDERED, PARTIAL, RECEIVED, CLOSED, CANCELLED
}