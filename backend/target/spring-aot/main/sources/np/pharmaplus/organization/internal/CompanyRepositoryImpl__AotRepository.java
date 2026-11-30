package np.pharmaplus.organization.internal;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.lang.String;
import java.util.List;
import org.springframework.aot.generate.Generated;
import org.springframework.data.jpa.repository.aot.AotRepositoryFragmentSupport;
import org.springframework.data.jpa.repository.query.QueryEnhancerSelector;
import org.springframework.data.repository.core.support.RepositoryFactoryBeanSupport;

/**
 * AOT generated JPA repository implementation for {@link CompanyRepository}.
 */
@Generated
public class CompanyRepositoryImpl__AotRepository extends AotRepositoryFragmentSupport {
  private final RepositoryFactoryBeanSupport.FragmentCreationContext context;

  private final EntityManager entityManager;

  public CompanyRepositoryImpl__AotRepository(EntityManager entityManager,
      RepositoryFactoryBeanSupport.FragmentCreationContext context) {
    super(QueryEnhancerSelector.DEFAULT_SELECTOR, context);
    this.entityManager = entityManager;
    this.context = context;
  }

  /**
   * AOT generated implementation of {@link CompanyRepository#existsByCode(java.lang.String)}.
   */
  public boolean existsByCode(String code) {
    String queryString = "SELECT c.id FROM Company c WHERE c.code = :code";
    Query query = this.entityManager.createQuery(queryString);
    query.setParameter("code", code);
    query.setMaxResults(1);

    return !query.getResultList().isEmpty();
  }

  /**
   * AOT generated implementation of {@link CompanyRepository#existsByPanVatNo(java.lang.String)}.
   */
  public boolean existsByPanVatNo(String panVatNo) {
    String queryString = "SELECT c.id FROM Company c WHERE c.panVatNo = :panVatNo";
    Query query = this.entityManager.createQuery(queryString);
    query.setParameter("panVatNo", panVatNo);
    query.setMaxResults(1);

    return !query.getResultList().isEmpty();
  }

  /**
   * AOT generated implementation of {@link CompanyRepository#findAllByOrderByCodeAsc()}.
   */
  public List<Company> findAllByOrderByCodeAsc() {
    String queryString = "SELECT c FROM Company c ORDER BY c.code asc";
    Query query = this.entityManager.createQuery(queryString);

    return (List<Company>) query.getResultList();
  }
}
