package fr.unify.app;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base commune des tests d'intégration : les propriétés dynamiques sont déclarées une seule fois
 * ici afin que le cache de contexte Spring reconnaisse une configuration identique et réutilise le
 * contexte entre classes (ADR 0038).
 */
abstract class SharedIntegrationTest {

  @DynamicPropertySource
  static void sharedInfrastructureProperties(DynamicPropertyRegistry registry) {
    SharedTestInfrastructure.register(registry);
  }
}
