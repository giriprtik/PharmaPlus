package np.pharmaplus.catalog.internal;

import org.springframework.data.domain.Sort;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

interface UnitOfMeasureRepository extends Repository<UnitOfMeasure, Long> {

    UnitOfMeasure saveAndFlush(UnitOfMeasure unit);

    Optional<UnitOfMeasure> findById(Long id);

    List<UnitOfMeasure> findAll(Sort sort);

    List<UnitOfMeasure> findByActive(boolean active, Sort sort);

    boolean existsByCode(String code);

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, Long id);
}