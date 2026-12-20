package fr.unify.identity.infrastructure.keycloak;

import fr.unify.identity.application.IdentityProviderPort;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(KeycloakAdminProperties.class)
public class KeycloakAdminConfiguration {

  @Bean
  IdentityProviderPort identityProviderPort(KeycloakAdminProperties properties) {
    return new KeycloakAdminAdapter(properties);
  }
}
