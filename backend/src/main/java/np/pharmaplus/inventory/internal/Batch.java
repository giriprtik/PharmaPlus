package np.pharmaplus.inventory.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import np.pharmaplus.inventory.api.BatchStatus;
import np.pharmaplus.shared.domain.BaseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "batch")
class Batch extends BaseEntity {

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "batch_no", nullable = false, updatable = false, length = 30)
    private String batchNo;

    @Column(name = "is_auto_number", nullable = false, updatable = false)
    private boolean autoNumber;

    @Column(name = "expiry_date", updatable = false)
    private LocalDate expiryDate;

    @Column(name = "mfg_date", updatable = false)
    private LocalDate mfgDate;

    @Enumerated(EnumType.STRING) @Column(name = "status", nullable = false, length = 20)
    private BatchStatus status = BatchStatus.AVAILABLE;

    @Column(name = "unit_cost", precision = 19, scale = 4)
    private BigDecimal unitCost;

    @Column(name = "mrp", precision = 19, scale = 4)
    private BigDecimal mrp;

    /** P5: only DefaultStockService, under the product lock. */
    void revalue(BigDecimal unitCost) { this.unitCost = unitCost; }
    void setMrp(BigDecimal mrp) { this.mrp = mrp; }

    BigDecimal getUnitCost() { return unitCost; }
    BigDecimal getMrp() { return mrp; }

    protected Batch() {}

    /** Only after BatchRules passed. Number and dates never change: a wrong batch is corrected by stock movements. */
    Batch(Long productId, String batchNo, boolean autoNumber, LocalDate mfgDate, LocalDate expiryDate) {
        this.productId = productId;
        this.batchNo = batchNo;
        this.autoNumber = autoNumber;
        this.mfgDate = mfgDate;
        this.expiryDate = expiryDate;
    }

    void changeStatus(BatchStatus status) { this.status = status; }

    Long getProductId() { return productId; }
    String getBatchNo() { return batchNo; }
    boolean isAutoNumber() { return autoNumber; }
    LocalDate getExpiryDate() { return expiryDate; }
    LocalDate getMfgDate() { return mfgDate; }
    BatchStatus getStatus() { return status; }
}