package np.pharmaplus.catalog.internal;

import np.pharmaplus.catalog.api.ProductKind;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

interface ProductRepository extends Repository<Product, Long> {

    Product saveAndFlush(Product product);

    void flush();

    Optional<Product> findById(Long id);

    boolean existsByCode(String code);

    /** categoryIds = the category and its descendants; ignored when anyCategory. */
    @Query("""
            select p from Product p
            where (:pattern is null or p.name like :pattern escape '!' or p.localName like :pattern escape '!'
                   or p.code like :pattern escape '!')
              and (:kind is null or p.kind = :kind)
              and (:active is null or p.active = :active)
              and (:anyCategory = true or p.categoryId in :categoryIds)
              and (:genericId is null
                   or exists (select 1 from ProductIngredient i where i.product = p and i.genericId = :genericId))""")
    Page<Product> search(@Param("pattern") String pattern, @Param("kind") ProductKind kind, @Param("active") Boolean active,
                         @Param("anyCategory") boolean anyCategory, @Param("categoryIds") Collection<Long> categoryIds,
                         @Param("genericId") Long genericId, Pageable pageable);
}