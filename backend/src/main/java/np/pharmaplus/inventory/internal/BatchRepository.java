package np.pharmaplus.inventory.internal;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

interface BatchRepository extends Repository<Batch, Long> {

    Batch save(Batch batch);

    Optional<Batch> findById(Long id);

    /** Locks the batch row, or the gap where it would be inserted, until commit. */
    @Query(value = """
            SELECT id FROM dbo.batch WITH (UPDLOCK, HOLDLOCK, ROWLOCK)
            WHERE product_id = :productId AND batch_no = :batchNo""", nativeQuery = true)
    Optional<Long> lockId(@Param("productId") long productId, @Param("batchNo") String batchNo);

    /** Counts today's automatic numbers for the product and locks that range, so concurrent receipts get distinct numbers. */
    @Query(value = """
        SELECT COUNT(*) FROM dbo.batch
        WHERE product_id = :productId AND batch_no LIKE :prefix + '%'""", nativeQuery = true)
    long lockCountWithPrefix(@Param("productId") long productId, @Param("prefix") String prefix);
}