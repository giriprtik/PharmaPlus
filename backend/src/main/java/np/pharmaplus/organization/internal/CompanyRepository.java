package np.pharmaplus.organization.internal;

import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Data access for Company  (~ a DbSet<Company> with only the operations we allow).
 *
 * Extends the bare Repository marker, not JpaRepository, so there are NO delete methods:
 * master data is deactivated, never deleted (standards.md section 1).
 * Spring Data implements every method below at startup, from its name.
 *
 * Package-private: only this module's service can use it. Other modules go through the service.
 */
interface CompanyRepository extends Repository<Company, Long> {

    /** Flush = write now, inside the service: real version/timestamps in the response, constraint errors surface here. */
    Company saveAndFlush(Company company);

    Optional<Company> findById(Long id);

    List<Company> findAllByOrderByCodeAsc();

    boolean existsByCode(String code);

    boolean existsByPanVatNo(String panVatNo);
}