package np.pharmaplus.inventory.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import np.pharmaplus.shared.domain.BaseEntity;
import np.pharmaplus.shared.domain.Qty;

import java.math.BigDecimal;

/** S3: the current quantity of one batch at one location. Changed only by StockService, under its row lock. */
@Entity
@Table(name = "stock_balance")
class StockBalance extends BaseEntity {

    @Column(name = "location_id", nullable = false, updatable = false)
    private Long locationId;

    @Column(name = "batch_id", nullable = false, updatable = false)
    private Long batchId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "qty_on_hand", nullable = false, precision = 19, scale = 4)
    private BigDecimal qtyOnHand = BigDecimal.ZERO;

    @Column(name = "qty_reserved", nullable = false, precision = 19, scale = 4)
    private BigDecimal qtyReserved = BigDecimal.ZERO;

    protected StockBalance() {}

    StockBalance(Long locationId, Long batchId, Long productId) {
        this.locationId = locationId;
        this.batchId = batchId;
        this.productId = productId;
    }

    /** @return the balance after the change */
    Qty add(Qty qty) {
        qtyOnHand = onHand().plus(qty).value();
        return onHand();
    }

    /** Callers check available() first; Qty.minus throws rather than ever going below zero (S4). */
    Qty remove(Qty qty) {
        qtyOnHand = onHand().minus(qty).value();
        return onHand();
    }

    Qty onHand() { return new Qty(qtyOnHand); }
    Qty reserved() { return new Qty(qtyReserved); }
    /** What can be issued now: on hand minus what POS carts hold (reservations arrive with POS). */
    Qty available() { return onHand().minus(reserved()); }

    Long getLocationId() { return locationId; }
    Long getBatchId() { return batchId; }
    Long getProductId() { return productId; }
}