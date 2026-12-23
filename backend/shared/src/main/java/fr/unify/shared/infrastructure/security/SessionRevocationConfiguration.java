package fr.unify.shared.infrastructure.security;

import fr.unify.shared.application.SessionRevocationPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Fournit le stockage des révocations de sessions (PostgreSQL) lorsqu'une source de données est
 * disponible, sinon un port inactif. Chargée même hors application web afin que les cas d'usage
 * d'identité puissent enregistrer une révocation.
 */
@Configuration(proxyBeanMethods = false)
public class SessionRevocationConfiguration {

  @Bean
  SessionRevocationPort sessionRevocationPort(ObjectProvider<JdbcTemplate> jdbcTemplate) {
    JdbcTemplate template = jdbcTemplate.getIfAvailable();
    return template == null ? SessionRevocationPort.NONE : new JdbcSessionRevocationStore(template);
  }
}
