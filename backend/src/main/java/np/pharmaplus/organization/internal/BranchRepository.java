package np.pharmaplus.organization.internal;

import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Data access for Branch. Every lookup is scoped to its company, so a branch id from
 * another company returns "not found" (IDOR protection), never someone else's data.
 */
interface BranchRepository extends Repository<Branch, Long> {

    Branch saveAndFlush(Branch branch);

    /** Used to stop a company being deactivated while it still has active branches. */
    boolean existsByCompanyIdAndActiveTrue(Long companyId);
    
    /** "companyId" = the company relationship's id; Spring Data reads it from the FK column, no join. */
    Optional<Branch> findByIdAndCompanyId(Long id, Long companyId);

    List<Branch> findByCompanyIdOrderByCodeAsc(Long companyId);

    boolean existsByCompanyIdAndCode(Long companyId, String code);
}