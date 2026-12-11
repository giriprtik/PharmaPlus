package np.pharmaplus.inventory.internal;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface StockTransferRepository extends JpaRepository<StockTransfer, Long> {

    /** ADR-025 T7: bumps the version as it locks, so lines-only edits are still caught (compare with version + 1). */
    @Lock(LockModeType.PESSIMISTIC_FORCE_INCREMENT)
    @Query("select t from StockTransfer t where t.id = :id")
    Optional<StockTransfer> lockById(@Param("id") long id);
}