package np.pharmaplus.platform.internal;

import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

interface DocSeriesRepository extends Repository<DocSeries, Long> {

    List<DocSeries> findByCompanyId(Long companyId);

    /** Always scoped to the company in the URL (IDOR protection). */
    Optional<DocSeries> findByIdAndCompanyId(Long id, Long companyId);

    DocSeries saveAndFlush(DocSeries series);
}