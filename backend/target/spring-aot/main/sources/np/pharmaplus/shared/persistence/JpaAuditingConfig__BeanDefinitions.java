package np.pharmaplus.shared.persistence;

import java.lang.String;
import java.time.Clock;
import org.springframework.aot.generate.Generated;
import org.springframework.beans.factory.aot.BeanInstanceSupplier;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.ConfigurationClassUtils;
import org.springframework.core.ResolvableType;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;

/**
 * Bean definitions for {@link JpaAuditingConfig}.
 */
@Generated
public class JpaAuditingConfig__BeanDefinitions {
  /**
   * Get the bean definition for 'jpaAuditingConfig'.
   */
  public static BeanDefinition getJpaAuditingConfigBeanDefinition() {
    RootBeanDefinition beanDefinition = new RootBeanDefinition(JpaAuditingConfig.class);
    beanDefinition.setTargetType(JpaAuditingConfig.class);
    ConfigurationClassUtils.initializeConfigurationClass(JpaAuditingConfig.class);
    beanDefinition.setInstanceSupplier(JpaAuditingConfig$$SpringCGLIB$$0::new);
    return beanDefinition;
  }

  /**
   * Get the bean instance supplier for 'auditorProvider'.
   */
  private static BeanInstanceSupplier<AuditorAware> getAuditorProviderInstanceSupplier() {
    return BeanInstanceSupplier.<AuditorAware>forFactoryMethod(JpaAuditingConfig$$SpringCGLIB$$0.class, "auditorProvider")
            .withGenerator((registeredBean) -> registeredBean.getBeanFactory().getBean("jpaAuditingConfig", JpaAuditingConfig.class).auditorProvider());
  }

  /**
   * Get the bean definition for 'auditorProvider'.
   */
  public static BeanDefinition getAuditorProviderBeanDefinition() {
    RootBeanDefinition beanDefinition = new RootBeanDefinition(AuditorAware.class);
    beanDefinition.setTargetType(ResolvableType.forClassWithGenerics(AuditorAware.class, String.class));
    beanDefinition.setFactoryBeanName("jpaAuditingConfig");
    beanDefinition.setInstanceSupplier(getAuditorProviderInstanceSupplier());
    return beanDefinition;
  }

  /**
   * Get the bean instance supplier for 'auditingDateTimeProvider'.
   */
  private static BeanInstanceSupplier<DateTimeProvider> getAuditingDateTimeProviderInstanceSupplier(
      ) {
    return BeanInstanceSupplier.<DateTimeProvider>forFactoryMethod(JpaAuditingConfig$$SpringCGLIB$$0.class, "auditingDateTimeProvider", Clock.class)
            .withGenerator((registeredBean, args) -> registeredBean.getBeanFactory().getBean("jpaAuditingConfig", JpaAuditingConfig.class).auditingDateTimeProvider(args.get(0)));
  }

  /**
   * Get the bean definition for 'auditingDateTimeProvider'.
   */
  public static BeanDefinition getAuditingDateTimeProviderBeanDefinition() {
    RootBeanDefinition beanDefinition = new RootBeanDefinition(DateTimeProvider.class);
    beanDefinition.setFactoryBeanName("jpaAuditingConfig");
    beanDefinition.setInstanceSupplier(getAuditingDateTimeProviderInstanceSupplier());
    return beanDefinition;
  }
}
