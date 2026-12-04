package np.pharmaplus.catalog.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

interface ManufacturerRepository extends Repository<Manufacturer, Long> {

    Manufacturer saveAndFlush(Manufacturer manufacturer);

    Optional<Manufacturer> findById(Long id);

    boolean existsByCode(String code);

    /** Case-insensitive through the database collation (CI). */
    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, Long id);

    List<Manufacturer> findAllById(Iterable<Long> ids);          // List<Manufacturer> in ManufacturerRepository

    @Query("""
            select m from Manufacturer m
            where (:pattern is null or m.name like :pattern escape '!' or m.code like :pattern escape '!')
              and (:active is null or m.active = :active)""")
    Page<Manufacturer> search(@Param("pattern") String pattern, @Param("active") Boolean active, Pageable pageable);
}