package np.pharmaplus.catalog.internal;

import org.springframework.data.domain.Sort;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

interface CustomFieldRepository extends Repository<CustomField, Long> {

    Sort ORDER = Sort.by("sortOrder").and(Sort.by("name")).and(Sort.by("id"));

    CustomField saveAndFlush(CustomField field);

    Optional<CustomField> findById(Long id);

    List<CustomField> findAll(Sort sort);

    List<CustomField> findByActive(boolean active, Sort sort);

    boolean existsByCode(String code);

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, Long id);
}