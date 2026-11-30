package np.pharmaplus;

import org.springframework.aot.generate.Generated;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.RootBeanDefinition;

/**
 * Bean definitions for {@link PharmaPlusApplication}.
 */
@Generated
public class PharmaPlusApplication__BeanDefinitions {
  /**
   * Get the bean definition for 'pharmaPlusApplication'.
   */
  public static BeanDefinition getPharmaPlusApplicationBeanDefinition() {
    RootBeanDefinition beanDefinition = new RootBeanDefinition(PharmaPlusApplication.class);
    beanDefinition.setInstanceSupplier(PharmaPlusApplication::new);
    return beanDefinition;
  }
}
