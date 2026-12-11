package np.pharmaplus.inventory.internal;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface TransferDiscrepancyRepository extends JpaRepository<TransferDiscrepancy, Long> {

    @Lock(LockModeType.PESSIMISTIC_FORCE_INCREMENT)
    @Query("select d from TransferDiscrepancy d where d.id = :id")
    Optional<TransferDiscrepancy> lockById(@Param("id") long id);
}