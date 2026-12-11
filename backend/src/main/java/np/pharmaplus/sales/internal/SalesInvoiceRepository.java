package np.pharmaplus.sales.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface SalesInvoiceRepository extends JpaRepository<SalesInvoice, Long> {

    Optional<SalesInvoice> findByLocationIdAndClientRef(long locationId, String clientRef);
}