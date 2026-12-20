package fr.unify.identity.infrastructure.keycloak;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "unify.identity.keycloak")
public record KeycloakAdminProperties(
    String adminUrl, String realm, String clientId, String clientSecret) {}
