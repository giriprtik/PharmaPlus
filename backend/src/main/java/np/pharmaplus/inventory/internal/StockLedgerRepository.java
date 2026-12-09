package np.pharmaplus.inventory.internal;

import org.springframework.data.repository.Repository;

import java.util.List;

interface StockLedgerRepository extends Repository<StockLedgerEntry, Long> {

    StockLedgerEntry save(StockLedgerEntry entry);

    List<StockLedgerEntry> findByLocationIdAndBatchIdOrderByIdAsc(Long locationId, Long batchId);
}