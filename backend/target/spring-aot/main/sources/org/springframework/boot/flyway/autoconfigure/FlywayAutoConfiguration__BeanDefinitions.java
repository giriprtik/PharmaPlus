package org.springframework.boot.flyway.autoconfigure;

import org.flywaydb.core.Flyway;
import org.springframework.aot.generate.Generated;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.aot.BeanInstanceSupplier;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.core.io.ResourceLoader;

/**
 * Bean definitions for {@link FlywayAutoConfiguration}.
 */
@Generated
public class FlywayAutoConfiguration__BeanDefinitions {
  /**
   * Get the bean definition for 'flywayAutoConfiguration'.
   */
  public static BeanDefinition getFlywayAutoConfigurationBeanDefinition() {
    RootBeanDefinition beanDefinition = new RootBeanDefinition(FlywayAutoConfiguration.class);
    beanDefinition.setInstanceSupplier(FlywayAutoConfiguration::new);
    return beanDefinition;
  }

  /**
   * Get the bean definition for 'stringOrNumberMigrationVersionConverter'.
   */
  public static BeanDefinition getStringOrNumberMigrationVersionConverterBeanDefinition() {
    RootBeanDefinition beanDefinition = new RootBeanDefinition(FlywayAutoConfiguration.class);
    beanDefinition.setTargetType(FlywayAutoConfiguration.StringOrNumberToMigrationVersionConverter.class);
    beanDefinition.setInstanceSupplier(BeanInstanceSupplier.<FlywayAutoConfiguration.StringOrNumberToMigrationVersionConverter>forFactoryMethod(FlywayAutoConfiguration.class, "stringOrNumberMigrationVersionConverter").withGenerator((registeredBean) -> FlywayAutoConfiguration.stringOrNumberMigrationVersionConverter()));
    return beanDefinition;
  }

  /**
   * Get the bean instance supplier for 'flywayDefaultDdlModeProvider'.
   */
  private static BeanInstanceSupplier<FlywaySchemaManagementProvider> getFlywayDefaultDdlModeProviderInstanceSupplier(
      ) {
    return BeanInstanceSupplier.<FlywaySchemaManagementProvider>forFactoryMethod(FlywayAutoConfiguration.class, "flywayDefaultDdlModeProvider", ObjectProvider.class)
            .withGenerator((registeredBean, args) -> registeredBean.getBeanFactory().getBean("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration", FlywayAutoConfiguration.class).flywayDefaultDdlModeProvider(args.get(0)));
  }

  /**
   * Get the bean definition for 'flywayDefaultDdlModeProvider'.
   */
  public static BeanDefinition getFlywayDefaultDdlModeProviderBeanDefinition() {
    RootBeanDefinition beanDefinition = new RootBeanDefinition(FlywaySchemaManagementProvider.class);
    beanDefinition.setFactoryBeanName("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration");
    beanDefinition.setInstanceSupplier(getFlywayDefaultDdlModeProviderInstanceSupplier());
    return beanDefinition;
  }

  /**
   * Bean definitions for {@link FlywayAutoConfiguration.FlywayConfiguration}.
   */
  @Generated
  public static class FlywayConfiguration {
    /**
     * Get the bean instance supplier for 'org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration$FlywayConfiguration'.
     */
    private static BeanInstanceSupplier<FlywayAutoConfiguration.FlywayConfiguration> getFlywayConfigurationInstanceSupplier(
        ) {
      return BeanInstanceSupplier.<FlywayAutoConfiguration.FlywayConfiguration>forConstructor(FlywayProperties.class)
              .withGenerator((registeredBean, args) -> new FlywayAutoConfiguration.FlywayConfiguration(args.get(0)));
    }

    /**
     * Get the bean definition for 'flywayConfiguration'.
     */
    public static BeanDefinition getFlywayConfigurationBeanDefinition() {
      RootBeanDefinition beanDefinition = new RootBeanDefinition(FlywayAutoConfiguration.FlywayConfiguration.class);
      beanDefinition.setInstanceSupplier(getFlywayConfigurationInstanceSupplier());
      return beanDefinition;
    }

    /**
     * Get the bean instance for 'resourceProviderCustomizer'.
     */
    private static NativeImageResourceProviderCustomizer getResourceProviderCustomizerInstance() {
      return new NativeImageResourceProviderCustomizer();
    }

    /**
     * Get the bean definition for 'resourceProviderCustomizer'.
     */
    public static BeanDefinition getResourceProviderCustomizerBeanDefinition() {
      RootBeanDefinition beanDefinition = new RootBeanDefinition(ResourceProviderCustomizer.class);
      beanDefinition.setFactoryBeanName("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration$FlywayConfiguration");
      beanDefinition.setInstanceSupplier(FlywayConfiguration::getResourceProviderCustomizerInstance);
      return beanDefinition;
    }

    /**
     * Get the bean instance supplier for 'flywayConnectionDetails'.
     */
    private static BeanInstanceSupplier<FlywayAutoConfiguration.PropertiesFlywayConnectionDetails> getFlywayConnectionDetailsInstanceSupplier(
        ) {
      return BeanInstanceSupplier.<FlywayAutoConfiguration.PropertiesFlywayConnectionDetails>forFactoryMethod(FlywayAutoConfiguration.FlywayConfiguration.class, "flywayConnectionDetails")
              .withGenerator((registeredBean) -> registeredBean.getBeanFactory().getBean("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration$FlywayConfiguration", FlywayAutoConfiguration.FlywayConfiguration.class).flywayConnectionDetails());
    }

    /**
     * Get the bean definition for 'flywayConnectionDetails'.
     */
    public static BeanDefinition getFlywayConnectionDetailsBeanDefinition() {
      RootBeanDefinition beanDefinition = new RootBeanDefinition(FlywayAutoConfiguration.PropertiesFlywayConnectionDetails.class);
      beanDefinition.setFactoryBeanName("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration$FlywayConfiguration");
      beanDefinition.setInstanceSupplier(getFlywayConnectionDetailsInstanceSupplier());
      return beanDefinition;
    }

    /**
     * Get the bean instance supplier for 'flyway'.
     */
    private static BeanInstanceSupplier<Flyway> getFlywayInstanceSupplier() {
      return BeanInstanceSupplier.<Flyway>forFactoryMethod(FlywayAutoConfiguration.FlywayConfiguration.class, "flyway", FlywayConnectionDetails.class, ResourceLoader.class, ObjectProvider.class, ObjectProvider.class, ObjectProvider.class, ObjectProvider.class, ObjectProvider.class, ResourceProviderCustomizer.class)
              .withGenerator((registeredBean, args) -> registeredBean.getBeanFactory().getBean("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration$FlywayConfiguration", FlywayAutoConfiguration.FlywayConfiguration.class).flyway(args.get(0), args.get(1), args.get(2), args.get(3), args.get(4), args.get(5), args.get(6), args.get(7)));
    }

    /**
     * Get the bean definition for 'flyway'.
     */
    public static BeanDefinition getFlywayBeanDefinition() {
      RootBeanDefinition beanDefinition = new RootBeanDefinition(Flyway.class);
      beanDefinition.setFactoryBeanName("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration$FlywayConfiguration");
      beanDefinition.setInstanceSupplier(getFlywayInstanceSupplier());
      return beanDefinition;
    }

    /**
     * Get the bean instance supplier for 'flywayInitializer'.
     */
    private static BeanInstanceSupplier<FlywayMigrationInitializer> getFlywayInitializerInstanceSupplier(
        ) {
      return BeanInstanceSupplier.<FlywayMigrationInitializer>forFactoryMethod(FlywayAutoConfiguration.FlywayConfiguration.class, "flywayInitializer", Flyway.class, ObjectProvider.class)
              .withGenerator((registeredBean, args) -> registeredBean.getBeanFactory().getBean("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration$FlywayConfiguration", FlywayAutoConfiguration.FlywayConfiguration.class).flywayInitializer(args.get(0), args.get(1)));
    }

    /**
     * Get the bean definition for 'flywayInitializer'.
     */
    public static BeanDefinition getFlywayInitializerBeanDefinition() {
      RootBeanDefinition beanDefinition = new RootBeanDefinition(FlywayMigrationInitializer.class);
      beanDefinition.setDependsOn("flyway");
      beanDefinition.setFactoryBeanName("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration$FlywayConfiguration");
      beanDefinition.setInstanceSupplier(getFlywayInitializerInstanceSupplier());
      return beanDefinition;
    }

    /**
     * Bean definitions for {@link FlywayAutoConfiguration.FlywayConfiguration.SqlServerConfiguration}.
     */
    @Generated
    public static class SqlServerConfiguration {
      /**
       * Get the bean definition for 'sqlServerConfiguration'.
       */
      public static BeanDefinition getSqlServerConfigurationBeanDefinition() {
        RootBeanDefinition beanDefinition = new RootBeanDefinition(FlywayAutoConfiguration.FlywayConfiguration.SqlServerConfiguration.class);
        beanDefinition.setInstanceSupplier(FlywayAutoConfiguration.FlywayConfiguration.SqlServerConfiguration::new);
        return beanDefinition;
      }

      /**
       * Get the bean instance supplier for 'sqlServerFlywayConfigurationCustomizer'.
       */
      private static BeanInstanceSupplier<FlywayAutoConfiguration.SqlServerFlywayConfigurationCustomizer> getSqlServerFlywayConfigurationCustomizerInstanceSupplier(
          ) {
        return BeanInstanceSupplier.<FlywayAutoConfiguration.SqlServerFlywayConfigurationCustomizer>forFactoryMethod(FlywayAutoConfiguration.FlywayConfiguration.SqlServerConfiguration.class, "sqlServerFlywayConfigurationCustomizer", FlywayProperties.class)
                .withGenerator((registeredBean, args) -> registeredBean.getBeanFactory().getBean("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration$FlywayConfiguration$SqlServerConfiguration", FlywayAutoConfiguration.FlywayConfiguration.SqlServerConfiguration.class).sqlServerFlywayConfigurationCustomizer(args.get(0)));
      }

      /**
       * Get the bean definition for 'sqlServerFlywayConfigurationCustomizer'.
       */
      public static BeanDefinition getSqlServerFlywayConfigurationCustomizerBeanDefinition() {
        RootBeanDefinition beanDefinition = new RootBeanDefinition(FlywayAutoConfiguration.SqlServerFlywayConfigurationCustomizer.class);
        beanDefinition.setFactoryBeanName("org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration$FlywayConfiguration$SqlServerConfiguration");
        beanDefinition.setInstanceSupplier(getSqlServerFlywayConfigurationCustomizerInstanceSupplier());
        return beanDefinition;
      }
    }
  }
}
