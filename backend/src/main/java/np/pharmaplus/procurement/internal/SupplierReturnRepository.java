package np.pharmaplus.procurement.internal;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface SupplierReturnRepository extends JpaRepository<SupplierReturn, Long> {

    /** Line-only edits still bump the version (PESSIMISTIC_WRITE alone wouldn't). */
    @Lock(LockModeType.PESSIMISTIC_FORCE_INCREMENT)
    @Query("select r from SupplierReturn r where r.id = :id")
    Optional<SupplierReturn> lockById(@Param("id") long id);
}