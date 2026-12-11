package np.pharmaplus.sales.internal;

import jakarta.validation.Valid;
import np.pharmaplus.sales.api.ReturnDtos.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

/** Access: SalesAccessRules (sales.return to take returns, sales.read to read credit notes). ADR-024. */
@RestController
@RequestMapping("/api/v1/sales/locations/{locationId}")
class SalesReturnController {

    private final SalesReturnService returns;
    private final ReturnPrintService prints;

    SalesReturnController(SalesReturnService returns, ReturnPrintService prints) {
        this.returns = returns;
        this.prints = prints;
    }

    @GetMapping("/invoices/{invoiceId}/returnable")
    ReturnableView returnable(@PathVariable long locationId, @PathVariable long invoiceId) {
        return returns.returnable(locationId, invoiceId);
    }

    @PostMapping("/returns/quote")
    ReturnQuoteView quote(@PathVariable long locationId, @Valid @RequestBody ReturnRequest body) {
        return returns.quote(locationId, body);
    }

    /** R2: 201 when created; 200 with the same credit note when this clientRef was already used. */
    @PostMapping("/returns")
    ResponseEntity<ReturnView> complete(@PathVariable long locationId, @Valid @RequestBody ReturnRequest body) {
        SalesReturnService.Outcome outcome = returns.complete(locationId, body);
        if (!outcome.created()) return ResponseEntity.ok(outcome.view());
        return ResponseEntity.created(URI.create("/api/v1/sales/locations/" + locationId + "/returns/" + outcome.view().id()))
                .body(outcome.view());
    }

    @GetMapping("/returns/{returnId}")
    ReturnView get(@PathVariable long locationId, @PathVariable long returnId) {
        return returns.get(locationId, returnId);
    }

    @PostMapping("/returns/{returnId}/print")
    CreditNotePrintView print(@PathVariable long locationId, @PathVariable long returnId) {
        return prints.print(locationId, returnId);
    }
}