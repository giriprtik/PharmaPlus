package np.pharmaplus.catalog.internal;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Set;

/** How a product is bought/sold, in base units. Never deleted; barcodes belong to it and are replaced on edit. */
@Entity
@Table(name = "pack_unit")
class PackUnit extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @Nationalized @Column(name = "name", nullable = false, length = 40)
    private String name;

    @Column(name = "base_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal baseQty;

    @Column(name = "is_base", nullable = false)
    private boolean base;

    @Column(name = "sellable", nullable = false)
    private boolean sellable = true;

    @Column(name = "purchasable", nullable = false)
    private boolean purchasable = true;

    @Column(name = "is_default_sale", nullable = false)
    private boolean defaultSale;

    @Column(name = "is_default_purchase", nullable = false)
    private boolean defaultPurchase;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    /** Owned by the pack, replaced on edit (orphanRemoval): barcodes have no history of their own. */
    @OneToMany(mappedBy = "pack", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<Barcode> barcodes = new LinkedHashSet<>();

    protected PackUnit() {}

    PackUnit(Product product) {
        this.product = product;
    }

    void apply(ProductSpec.PackSpec spec) {
        this.name = spec.name().strip();
        this.baseQty = spec.baseQty();
        this.base = spec.base();
        this.sellable = spec.sellable();
        this.purchasable = spec.purchasable();
        this.defaultSale = spec.defaultSale();
        this.defaultPurchase = spec.defaultPurchase();
        this.active = spec.active();
    }

    Set<Barcode> barcodes() { return barcodes; }

    Product getProduct() { return product; }
    String getName() { return name; }
    BigDecimal getBaseQty() { return baseQty; }
    boolean isBase() { return base; }
    boolean isSellable() { return sellable; }
    boolean isPurchasable() { return purchasable; }
    boolean isDefaultSale() { return defaultSale; }
    boolean isDefaultPurchase() { return defaultPurchase; }
    boolean isActive() { return active; }

        /**
     * Update phase 1: free this pack's unique name and default flags so phase 2 can hand them to another pack.
     * Without it, swapping "default sale" or names between two packs trips the unique indexes, because Hibernate
     * writes the rows in its own order, not ours. The temporary name never commits (same transaction).
     */
        void releaseUniques(boolean rename, boolean dropDefaultSale, boolean dropDefaultPurchase) {
            if (rename) this.name = "~" + getId();
            if (dropDefaultSale) this.defaultSale = false;
            if (dropDefaultPurchase) this.defaultPurchase = false;
        }
}