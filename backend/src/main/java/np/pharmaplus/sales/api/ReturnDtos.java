package np.pharmaplus.sales.api;

import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** ADR-024. qty is in the invoice line's pack. destination: RESTOCK or QUARANTINE. */
public final class ReturnDtos {

    private ReturnDtos() {}

    public record ReturnLineRequest(Long invoiceLineId, BigDecimal qty, String destination) {}

    /** method: CASH, CARD or QR. */
    public record RefundRequest(String method, BigDecimal amount, @Size(max = 100) String reference) {}

    /** clientRef: the return's UUID (idempotency + override target "RETURN:<clientRef>"). */
    public record ReturnRequest(String clientRef, Long invoiceId, @Size(max = 200) String reason,
                                List<ReturnLineRequest> lines, List<RefundRequest> refunds, String overrideToken) {}

    public record ReturnLineView(int lineNo, long invoiceLineId, long productId, String productName, String packName,
                                 String batchNo, LocalDate expiryDate, BigDecimal qty, BigDecimal baseQty,
                                 BigDecimal grossAmount, BigDecimal discountAmount, BigDecimal vatAmount, BigDecimal netAmount,
                                 String destination, long toLocationId) {}

    public record RefundView(String method, BigDecimal amount, String reference) {}

    public record ReturnView(long id, String docNo, LocalDate returnDate, Instant issuedAt, String cashier, long locationId,
                             long invoiceId, String invoiceDocNo, String reason, List<ReturnLineView> lines,
                             SaleDtos.Totals totals, List<RefundView> refunds, String overridesUsed) {}
}