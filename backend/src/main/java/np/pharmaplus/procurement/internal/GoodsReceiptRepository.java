package np.pharmaplus.procurement.internal;

import jakarta.persistence.LockModeType;
import np.pharmaplus.procurement.api.GoodsReceiptStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface GoodsReceiptRepository extends JpaRepository<GoodsReceipt, Long> {

    @Lock(LockModeType.PESSIMISTIC_FORCE_INCREMENT)
    @Query("select g from GoodsReceipt g where g.id = :id")
    Optional<GoodsReceipt> lockById(@Param("id") long id);

    @Query("""
            select g from GoodsReceipt g
            where g.locationId = :locationId
              and (:status is null or g.status = :status)
              and (:supplierId is null or g.supplierId = :supplierId)""")
    Page<GoodsReceipt> search(@Param("locationId") long locationId, @Param("status") GoodsReceiptStatus status,
                              @Param("supplierId") Long supplierId, Pageable pageable);

    /** P7: one bill per supplier (cancelled receipts don't count). receiptId = the one being edited, or -1. */
    @Query("""
            select count(g) > 0 from GoodsReceipt g
            where g.supplierId = :supplierId and g.supplierInvoiceNo = :invoiceNo
              and g.status <> np.pharmaplus.procurement.api.GoodsReceiptStatus.CANCELLED and g.id <> :receiptId""")
    boolean invoiceTaken(@Param("supplierId") long supplierId, @Param("invoiceNo") String invoiceNo,
                         @Param("receiptId") long receiptId);
}