package np.pharmaplus.inventory.api;

import np.pharmaplus.inventory.api.StockCommands.Issue;
import np.pharmaplus.inventory.api.StockCommands.Receive;
import np.pharmaplus.inventory.api.StockCommands.Result;
import np.pharmaplus.inventory.api.StockCommands.Transfer;
import np.pharmaplus.inventory.api.StockCommands.TransferResult;
import np.pharmaplus.inventory.api.StockCommands.Valuation;

/**
 * ADR-021: the only way stock changes. Joins the caller's transaction (a purchase or a sale posts its document and
 * its stock together) or starts one. Errors: INVENTORY_RULES_VIOLATED (violations), INSUFFICIENT_STOCK
 * (available, requested), REFERENCE_NOT_FOUND (field), BATCH_NOT_FOUND.
 */
public interface StockService {

    Result receive(Receive command);

    Result issue(Issue command);

    TransferResult transfer(Transfer command);

    /** As receive(command), also valuing the batch (weighted average cost, MRP set once). Used by goods receipts. */
    Result receive(Receive command, Valuation valuation);

    /** Take every product's stock lock now, in id order (ADR-021 S5). Callers that plan then issue (sales) use it. */
    void lockProducts(java.util.Collection<Long> productIds);

    /** Back into an existing batch, at its current unit cost (average unchanged). Expired batches allowed. */
    Result returnInto(StockCommands.ReturnIn command);
}