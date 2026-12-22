package fr.unify.shared.infrastructure.outbox;

import fr.unify.shared.application.DomainEventPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/** Configuration de l'adaptateur outbox partagé par le backend et le worker (ADR 0036). */
@Configuration(proxyBeanMethods = false)
public class OutboxConfiguration {

  @Bean
  DomainEventPublisher domainEventPublisher(
      JdbcTemplate jdbcTemplate, @Value("${unify.jobs.max-attempts:5}") int maxAttempts) {
    return new JdbcOutboxAdapter(jdbcTemplate, maxAttempts);
  }
}
