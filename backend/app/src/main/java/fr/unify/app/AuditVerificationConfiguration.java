package fr.unify.app;

import fr.unify.identity.application.VerifyAuditChainUseCase;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class AuditVerificationConfiguration {

  @Bean
  @ConditionalOnProperty(prefix = "unify.audit.verify", name = "enabled", havingValue = "true")
  ApplicationRunner auditVerificationRunner(VerifyAuditChainUseCase useCase) {
    return new AuditVerificationRunner(useCase);
  }
}
