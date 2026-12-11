package np.pharmaplus.sales.api;

import jakarta.validation.constraints.Size;
import np.pharmaplus.sales.api.SaleDtos.PaymentView;
import np.pharmaplus.sales.api.SaleDtos.SaleLineView;
import np.pharmaplus.sales.api.SaleDtos.Totals;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Cost is deliberately absent from every view: cashiers don't see margins (reports will). */
public final class SaleDtos {

    private SaleDtos() {}

    /** qty in packs of packUnitId (the base pack for loose units). discountPercent: this line's own, optional. */
    public record SaleLineRequest(Long productId, Long packUnitId, BigDecimal qty, BigDecimal discountPercent) {}

    /** method: CASH, CARD or QR. */
    public record TenderRequest(String method, BigDecimal amount, @Size(max = 100) String reference) {}

    /** clientRef: the cart's UUID (idempotency + override target "SALE:<clientRef>"). payments are ignored by quote. */
    public record SaleRequest(String clientRef, List<SaleLineRequest> lines, BigDecimal invoiceDiscountPercent,
                              @Size(max = 150) String customerName, String customerPan, @Size(max = 150) String prescriberName,
                              @Size(max = 20) String prescriberNmcNo, @Size(max = 150) String patientName,
                              List<TenderRequest> payments, String discountOverrideToken, String belowCostOverrideToken) {}

    public record Problem(int line, String code) {}

    public record Shortage(int line, BigDecimal available) {}

    /** One batch-wise line. cartLine: which request line it came from (1-based). */
    public record SaleLineView(int lineNo, int cartLine, long productId, String productCode, String productName,
                               long packUnitId, String packName, BigDecimal packSize, long batchId, String batchNo,
                               LocalDate expiryDate, BigDecimal qty, BigDecimal baseQty, BigDecimal unitPrice,
                               BigDecimal grossAmount, BigDecimal discountPercent, BigDecimal discountAmount, boolean vatable,
                               BigDecimal vatAmount, BigDecimal netAmount, boolean prescriptionRequired) {}

    public record Totals(BigDecimal gross, BigDecimal discount, BigDecimal taxable, BigDecimal exempt, BigDecimal vat,
                         BigDecimal total) {}

    public record QuoteView(List<SaleLineView> lines, Totals totals, BigDecimal vatRatePercent, boolean prescriberRequired,
                            boolean discountOverrideRequired, boolean belowCostOverrideRequired, List<Problem> problems,
                            List<Shortage> shortages) {}

    public record PaymentView(String method, BigDecimal amount, String reference) {}

    /** One row of the day list. paymentMethods in tender order, e.g. [CASH, QR]. */
    public record InvoiceSummary(long id, String docNo, Instant issuedAt, String cashier, String customerName,
        BigDecimal total, List<String> paymentMethods) {}

    /** total = matching invoices; dayTotal = their sum (the whole filtered day, not just this page). */
    public record DayListView(LocalDate date, List<InvoiceSummary> items, int page, int size, long total,
        BigDecimal dayTotal) {}

    /** Who issued the invoice. Read live from the organization (see F91). */
    public record Seller(String companyName, String legalName, String panVatNo, String companyAddress, String companyPhone,
                         String branchName, String branchAddress, String branchPhone, String locationName) {}

    public record InvoiceView(long id, String docNo, LocalDate invoiceDate, Instant issuedAt, String cashier, long locationId,
                              String customerName, String customerPan, String prescriberName, String prescriberNmcNo,
                              String patientName, BigDecimal vatRatePercent, List<SaleLineView> lines, Totals totals,
                              List<PaymentView> payments, BigDecimal paid, BigDecimal change, String overridesUsed,
                              String invoiceDateBs, String amountInWords, Seller seller) {}

    /** copyNo 1 = the original; later prints must be marked as copies. */
    public record PrintView(int copyNo, boolean original, String printedBy, InvoiceView invoice) {}
}