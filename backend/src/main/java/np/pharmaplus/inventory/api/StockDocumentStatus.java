// StockDocumentStatus.java
package np.pharmaplus.inventory.api;

public enum StockDocumentStatus {
    DRAFT, SUBMITTED, POSTED, REJECTED, CANCELLED;

    public boolean isFinal() {
        return this == POSTED || this == REJECTED || this == CANCELLED;
    }
}