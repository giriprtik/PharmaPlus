package org.springframework.aop.target;

import org.springframework.aot.generate.Generated;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.RootBeanDefinition;

/**
 * Bean definitions for {@link LazyInitTargetSource}.
 */
@Generated
public class LazyInitTargetSource__BeanDefinitions {
  /**
   * Get the inner-bean definition for 'targetSource'.
   */
  public static BeanDefinition getTargetSourceBeanDefinition() {
    RootBeanDefinition beanDefinition = new RootBeanDefinition(LazyInitTargetSource.class);
    beanDefinition.getPropertyValues().addPropertyValue("targetBeanName", "auditorProvider");
    beanDefinition.setInstanceSupplier(LazyInitTargetSource::new);
    return beanDefinition;
  }
}
