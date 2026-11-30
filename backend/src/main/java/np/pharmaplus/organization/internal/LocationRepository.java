package np.pharmaplus.organization.internal;

import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

/** Data access for Location, always scoped to its branch. */
interface LocationRepository extends Repository<Location, Long> {

    Location save(Location location);

    Optional<Location> findByIdAndBranchId(Long id, Long branchId);

    List<Location> findByBranchIdOrderByCodeAsc(Long branchId);

    boolean existsByBranchIdAndCode(Long branchId, String code);
}