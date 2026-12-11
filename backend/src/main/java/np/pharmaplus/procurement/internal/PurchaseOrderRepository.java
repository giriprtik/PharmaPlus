package np.pharmaplus.procurement.internal;

import jakarta.persistence.LockModeType;
import np.pharmaplus.procurement.api.PurchaseOrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    @Lock(LockModeType.PESSIMISTIC_FORCE_INCREMENT)
    @Query("select o from PurchaseOrder o where o.id = :id")
    Optional<PurchaseOrder> lockById(@Param("id") long id);

    @Query("""
            select o from PurchaseOrder o
            where o.locationId = :locationId
              and (:status is null or o.status = :status)
              and (:supplierId is null or o.supplierId = :supplierId)""")
    Page<PurchaseOrder> search(@Param("locationId") long locationId, @Param("status") PurchaseOrderStatus status,
                               @Param("supplierId") Long supplierId, Pageable pageable);
}