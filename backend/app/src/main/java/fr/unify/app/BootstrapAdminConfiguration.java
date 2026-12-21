package fr.unify.app;

import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(BootstrapAdminProperties.class)
class BootstrapAdminConfiguration {

  @Bean
  @ConditionalOnProperty(prefix = "unify.bootstrap", name = "enabled", havingValue = "true")
  ApplicationRunner bootstrapAdminRunner(
      BootstrapAdminProperties properties, BootstrapFirstAdministratorUseCase useCase) {
    return new BootstrapAdminRunner(properties, useCase);
  }
}
