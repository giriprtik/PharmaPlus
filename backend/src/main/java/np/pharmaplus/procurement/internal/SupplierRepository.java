package np.pharmaplus.procurement.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface SupplierRepository extends Repository<Supplier, Long> {

    Supplier saveAndFlush(Supplier supplier);

    Optional<Supplier> findById(Long id);

    boolean existsByCode(String code);

    boolean existsByPanVatNo(String panVatNo);

    boolean existsByPanVatNoAndIdNot(String panVatNo, Long id);

    java.util.List<Supplier> findAllById(Iterable<Long> ids);

    @Query("""
            select s from Supplier s
            where (:pattern is null or s.name like :pattern escape '!' or s.code like :pattern escape '!'
                   or s.panVatNo like :pattern escape '!')
              and (:active is null or s.active = :active)""")
    Page<Supplier> search(@Param("pattern") String pattern, @Param("active") Boolean active, Pageable pageable);
}