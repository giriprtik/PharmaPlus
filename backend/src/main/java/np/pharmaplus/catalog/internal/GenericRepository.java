package np.pharmaplus.catalog.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

interface GenericRepository extends Repository<Generic, Long> {

    Generic saveAndFlush(Generic generic);

    Optional<Generic> findById(Long id);

    boolean existsByCode(String code);

    /** Case-insensitive through the database collation (CI). */
    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, Long id);

    List<Generic> findAllById(Iterable<Long> ids);          // List<Manufacturer> in ManufacturerRepository

    @Query("""
            select g from Generic g
            where (:pattern is null or g.name like :pattern escape '!' or g.code like :pattern escape '!')
              and (:active is null or g.active = :active)""")
    Page<Generic> search(@Param("pattern") String pattern, @Param("active") Boolean active, Pageable pageable);
}