package np.pharmaplus.inventory.internal;

import jakarta.persistence.LockModeType;
import np.pharmaplus.inventory.api.StockDocumentStatus;
import np.pharmaplus.inventory.api.StockDocumentType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface StockDocumentRepository extends JpaRepository<StockDocument, Long> {

    /** Row lock for every change: two approvers clicking at once can't both post. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from StockDocument d where d.id = :id")
    Optional<StockDocument> lockById(@Param("id") long id);

    @Query("""
            select d from StockDocument d
            where d.locationId = :locationId
              and (:type is null or d.type = :type)
              and (:status is null or d.status = :status)""")
    Page<StockDocument> search(@Param("locationId") long locationId, @Param("type") StockDocumentType type,
                               @Param("status") StockDocumentStatus status, Pageable pageable);
}