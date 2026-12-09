package np.pharmaplus.procurement.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class PurchaseOrderDtos {

    private PurchaseOrderDtos() {}

    /** Quantities in packs of the chosen pack unit; rate is NPR per pack before discount and VAT. */
    public record OrderLineRequest(Long productId, Long packUnitId, BigDecimal qty, BigDecimal freeQty, BigDecimal rate,
                                   BigDecimal discountPercent) {}

    public record CreateOrderRequest(Long supplierId, LocalDate expectedDate, @Size(max = 500) String note,
                                     List<OrderLineRequest> lines) {}

    public record UpdateOrderRequest(Long supplierId, LocalDate expectedDate, @Size(max = 500) String note,
                                     List<OrderLineRequest> lines, @NotNull Long version) {}

    public record VersionRequest(@NotNull Long version) {}

    public record Amounts(BigDecimal gross, BigDecimal discount, BigDecimal net, BigDecimal vat, BigDecimal total) {}

    public record OrderLineView(int lineNo, long productId, String productCode, String productName, long packUnitId,
                                String packName, BigDecimal packSize, boolean vatable, BigDecimal qty, BigDecimal freeQty,
                                BigDecimal rate, BigDecimal discountPercent, BigDecimal receivedQty, Amounts amounts) {}

    /** Amounts use the VAT rate in force now (a PO is not a tax document; the GRN stores its rate). */
    public record OrderView(long id, String docNo, PurchaseOrderStatus status, long locationId, long supplierId,
                            String supplierName, String supplierPan, LocalDate orderDate, LocalDate expectedDate,
                            String note, String createdBy, Instant createdAt, String orderedBy, Instant orderedAt,
                            String closedBy, Instant closedAt, long version, BigDecimal vatRatePercent,
                            List<OrderLineView> lines, Amounts totals) {}

    public record OrderSummary(long id, String docNo, PurchaseOrderStatus status, long supplierId, String supplierName,
                               LocalDate orderDate, LocalDate expectedDate, String createdBy, Instant createdAt,
                               long version) {}
}