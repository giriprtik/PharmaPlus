package np.pharmaplus.procurement.api;

import np.pharmaplus.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum ProcurementErrors implements ErrorCode {

    /** Details: "id". */
    SUPPLIER_NOT_FOUND(HttpStatus.NOT_FOUND),
    DUPLICATE_SUPPLIER_CODE(HttpStatus.CONFLICT),
    /** Another supplier has this PAN/VAT number. */
    DUPLICATE_PAN(HttpStatus.CONFLICT),
    /** Details: "violations" (codes) and "lines" ({line, code}; line 0 = the header). */
    PROCUREMENT_RULES_VIOLATED(HttpStatus.UNPROCESSABLE_CONTENT),
    /** No such purchase order at this location. */
    PURCHASE_ORDER_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** The order's status doesn't allow that action. Details: status, target. */
    PURCHASE_ORDER_STATE(HttpStatus.CONFLICT),
    /** No such goods receipt at this location. */
    GOODS_RECEIPT_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** The receipt's status doesn't allow that action. Details: status, target. */
    GOODS_RECEIPT_STATE(HttpStatus.CONFLICT),
    /** This supplier's invoice number is already on another receipt. Details: supplierInvoiceNo. */
    DUPLICATE_SUPPLIER_INVOICE(HttpStatus.CONFLICT),
    /** A field breaks its format; details: "field" (code, panVatNo, email, phone). */
    SUPPLIER_INVALID(HttpStatus.UNPROCESSABLE_CONTENT);

    private final HttpStatus status;

    ProcurementErrors(HttpStatus status) {
        this.status = status;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return name();
    }
}