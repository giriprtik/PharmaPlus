package np.pharmaplus.inventory.internal;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface StockBalanceRepository extends Repository<StockBalance, Long> {

    StockBalance save(StockBalance balance);

    Optional<StockBalance> findById(Long id);

    Optional<StockBalance> findByLocationIdAndBatchId(Long locationId, Long batchId);

    /** S5: lock before reading the quantity. Also locks the gap, so a missing row is created only once. */
    @Query(value = """
            SELECT id FROM dbo.stock_balance WITH (UPDLOCK, HOLDLOCK, ROWLOCK)
            WHERE location_id = :locationId AND batch_id = :batchId""", nativeQuery = true)
    Optional<Long> lockId(@Param("locationId") long locationId, @Param("batchId") long batchId);
}