package np.pharmaplus.catalog.internal;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

interface ProductCategoryRepository extends Repository<ProductCategory, Long> {

    ProductCategory saveAndFlush(ProductCategory category);

    Optional<ProductCategory> findById(Long id);

    List<ProductCategory> findAll(Sort sort);

    List<ProductCategory> findByActive(boolean active, Sort sort);

    boolean existsByCode(String code);

    boolean existsByParentIdAndActiveTrue(Long parentId);

    /** Explicit null handling: "parent_id = NULL" is never true in SQL. */
    @Query("""
            select count(c) > 0 from ProductCategory c
            where ((:parentId is null and c.parentId is null) or c.parentId = :parentId)
              and c.name = :name and (:excludeId is null or c.id <> :excludeId)""")
    boolean siblingNamed(@Param("parentId") Long parentId, @Param("name") String name, @Param("excludeId") Long excludeId);
}