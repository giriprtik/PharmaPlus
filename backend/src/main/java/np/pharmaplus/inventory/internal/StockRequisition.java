package np.pharmaplus.inventory.internal;

import jakarta.persistence.*;
import np.pharmaplus.inventory.api.RequisitionStatus;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Status is kept in step by RequisitionStatusRefresher (JDBC), never set here after creation. */
@Entity
@Table(name = "stock_requisition")
class StockRequisition extends BaseEntity {

    @Nationalized private String docNo;
    private long companyId;
    private long requestingLocationId;
    private long supplyingLocationId;
    @Enumerated(EnumType.STRING) private RequisitionStatus status = RequisitionStatus.OPEN;
    @Nationalized private String note;

    @OneToMany(mappedBy = "requisition", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo")
    private List<StockRequisitionLine> lines = new ArrayList<>();

    protected StockRequisition() {}

    StockRequisition(String docNo, long companyId, long requestingLocationId, long supplyingLocationId, String note) {
        this.docNo = docNo;
        this.companyId = companyId;
        this.requestingLocationId = requestingLocationId;
        this.supplyingLocationId = supplyingLocationId;
        this.note = note;
    }

    void addLine(long productId, long packUnitId, BigDecimal qty, BigDecimal baseQty) {
        lines.add(new StockRequisitionLine(this, lines.size() + 1, productId, packUnitId, qty, baseQty));
    }

    long getRequestingLocationId() { return requestingLocationId; }
    long getSupplyingLocationId() { return supplyingLocationId; }
    RequisitionStatus getStatus() { return status; }
    String getDocNo() { return docNo; }
}