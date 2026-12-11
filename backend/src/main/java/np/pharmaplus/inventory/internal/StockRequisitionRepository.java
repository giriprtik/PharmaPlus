package np.pharmaplus.inventory.internal;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface StockRequisitionRepository extends JpaRepository<StockRequisition, Long> {

    @Lock(LockModeType.PESSIMISTIC_FORCE_INCREMENT)
    @Query("select r from StockRequisition r where r.id = :id")
    Optional<StockRequisition> lockById(@Param("id") long id);
}