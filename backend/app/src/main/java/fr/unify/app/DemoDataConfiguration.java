package fr.unify.app;

import fr.unify.identity.application.LoadDemoDataUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/**
 * Active le chargement des données de démonstration uniquement en développement et en test
 * ({@code @Profile({"dev & !prod", "test & !prod"})}) et lorsque {@code unify.demo.enabled=true} :
 * jamais en production, même si la propriété était activée par erreur ou si les profils {@code
 * dev}/{@code test} étaient combinés à {@code prod} (ADR 0032).
 */
@Configuration(proxyBeanMethods = false)
@Profile({"dev & !prod", "test & !prod"})
@ConditionalOnProperty(prefix = "unify.demo", name = "enabled", havingValue = "true")
class DemoDataConfiguration {

  @Bean
  DemoDataRunner demoDataRunner(LoadDemoDataUseCase useCase, Environment environment) {
    return new DemoDataRunner(useCase, environment);
  }
}
