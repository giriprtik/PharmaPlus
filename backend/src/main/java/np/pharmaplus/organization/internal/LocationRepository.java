package np.pharmaplus.organization.internal;

import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

/** Data access for Location, always scoped to its branch. */
interface LocationRepository extends Repository<Location, Long> {

    Location saveAndFlush(Location location);

    /** Used to stop a branch being deactivated while it still has active locations. */
    boolean existsByBranchIdAndActiveTrue(Long branchId);
    
    Optional<Location> findByIdAndBranchId(Long id, Long branchId);

    List<Location> findByBranchIdOrderByCodeAsc(Long branchId);

    boolean existsByBranchIdAndCode(Long branchId, String code);
}