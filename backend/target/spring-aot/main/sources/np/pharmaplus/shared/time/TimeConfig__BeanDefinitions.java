package np.pharmaplus.shared.time;

import java.time.Clock;
import org.springframework.aot.generate.Generated;
import org.springframework.beans.factory.aot.BeanInstanceSupplier;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.ConfigurationClassUtils;

/**
 * Bean definitions for {@link TimeConfig}.
 */
@Generated
public class TimeConfig__BeanDefinitions {
  /**
   * Get the bean definition for 'timeConfig'.
   */
  public static BeanDefinition getTimeConfigBeanDefinition() {
    RootBeanDefinition beanDefinition = new RootBeanDefinition(TimeConfig.class);
    beanDefinition.setTargetType(TimeConfig.class);
    ConfigurationClassUtils.initializeConfigurationClass(TimeConfig.class);
    beanDefinition.setInstanceSupplier(TimeConfig$$SpringCGLIB$$0::new);
    return beanDefinition;
  }

  /**
   * Get the bean instance supplier for 'clock'.
   */
  private static BeanInstanceSupplier<Clock> getClockInstanceSupplier() {
    return BeanInstanceSupplier.<Clock>forFactoryMethod(TimeConfig$$SpringCGLIB$$0.class, "clock")
            .withGenerator((registeredBean) -> registeredBean.getBeanFactory().getBean("timeConfig", TimeConfig.class).clock());
  }

  /**
   * Get the bean definition for 'clock'.
   */
  public static BeanDefinition getClockBeanDefinition() {
    RootBeanDefinition beanDefinition = new RootBeanDefinition(Clock.class);
    beanDefinition.setFactoryBeanName("timeConfig");
    beanDefinition.setInstanceSupplier(getClockInstanceSupplier());
    return beanDefinition;
  }
}
