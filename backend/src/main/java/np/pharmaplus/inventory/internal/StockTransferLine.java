package np.pharmaplus.inventory.internal;

import jakarta.persistence.*;
import np.pharmaplus.shared.domain.BaseEntity;

import java.math.BigDecimal;

@Entity
@Table(name = "stock_transfer_line")
class StockTransferLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_transfer_id", nullable = false, updatable = false)
    private StockTransfer transfer;

    private int lineNo;
    private long productId;
    private long batchId;
    @Column(name = "stock_requisition_line_id") private Long requisitionLineId;
    @Column(precision = 19, scale = 4) private BigDecimal qty;
    @Column(precision = 19, scale = 4) private BigDecimal receivedQty;

    protected StockTransferLine() {}

    StockTransferLine(StockTransfer transfer, int lineNo, long productId, long batchId, BigDecimal qty, Long requisitionLineId) {
        this.transfer = transfer;
        this.lineNo = lineNo;
        this.productId = productId;
        this.batchId = batchId;
        this.qty = qty;
        this.requisitionLineId = requisitionLineId;
    }

    void setReceivedQty(BigDecimal receivedQty) { this.receivedQty = receivedQty; }

    int getLineNo() { return lineNo; }
    long getProductId() { return productId; }
    long getBatchId() { return batchId; }
    Long getRequisitionLineId() { return requisitionLineId; }
    BigDecimal getQty() { return qty; }
    BigDecimal getReceivedQty() { return receivedQty; }
}