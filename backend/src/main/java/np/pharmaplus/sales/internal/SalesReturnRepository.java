package np.pharmaplus.sales.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface SalesReturnRepository extends JpaRepository<SalesReturn, Long> {

    Optional<SalesReturn> findByLocationIdAndClientRef(long locationId, String clientRef);
}