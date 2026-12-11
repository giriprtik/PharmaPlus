package np.pharmaplus.sales.internal;

import jakarta.validation.Valid;
import np.pharmaplus.sales.api.SaleDtos.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;

/** Access: SalesAccessRules (sales.sell / sales.read at the selling location). ADR-023. */
@RestController
@RequestMapping("/api/v1/sales/locations/{locationId}")
class SalesController {

    private final SaleService sales;
    private final SalesInvoiceQuery query;
    private final InvoicePrintService prints;

    SalesController(SaleService sales, SalesInvoiceQuery query, InvoicePrintService prints) {
        this.sales = sales;
        this.query = query;
        this.prints = prints;
    }

    /** Price + plan, problems listed, stock untouched. */
    @PostMapping("/quote")
    QuoteView quote(@PathVariable long locationId, @Valid @RequestBody SaleRequest body) {
        return sales.quote(locationId, body);
    }

    /** S1/S2: issue the invoice. 201 when created; 200 with the same invoice when this clientRef was already issued. */
    @PostMapping("/invoices")
    ResponseEntity<InvoiceView> complete(@PathVariable long locationId, @Valid @RequestBody SaleRequest body) {
        SaleService.Outcome outcome = sales.completeSale(locationId, body);
        if (!outcome.created()) return ResponseEntity.ok(outcome.invoice());
        return ResponseEntity.created(URI.create("/api/v1/sales/locations/" + locationId + "/invoices/" + outcome.invoice().id()))
                .body(outcome.invoice());
    }

    @GetMapping("/invoices/{invoiceId}")
    InvoiceView get(@PathVariable long locationId, @PathVariable long invoiceId) {
        return sales.get(locationId, invoiceId);
    }

    /** The day list. date defaults to today (Nepal). */
    @GetMapping("/invoices")
    DayListView day(@PathVariable long locationId,
                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                    @RequestParam(required = false) String q,
                    @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return query.day(locationId, date != null ? date : LocalDate.now(SaleService.NEPAL), q, page, size);
    }

    /** Records the print; copyNo > 1 must be printed as a copy. */
    @PostMapping("/invoices/{invoiceId}/print")
    PrintView print(@PathVariable long locationId, @PathVariable long invoiceId) {
        return prints.print(locationId, invoiceId);
    }
}