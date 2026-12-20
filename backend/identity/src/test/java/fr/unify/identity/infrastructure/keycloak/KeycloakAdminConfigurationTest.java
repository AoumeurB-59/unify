package fr.unify.identity.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.IdentityProviderPort;
import org.junit.jupiter.api.Test;

class KeycloakAdminConfigurationTest {

  @Test
  void createsKeycloakAdminAdapterAsIdentityProviderPort() {
    KeycloakAdminConfiguration configuration = new KeycloakAdminConfiguration();

    IdentityProviderPort port =
        configuration.identityProviderPort(
            new KeycloakAdminProperties("http://localhost:8180", "unify", "id", "secret"));

    assertThat(port).isInstanceOf(KeycloakAdminAdapter.class);
  }
}
