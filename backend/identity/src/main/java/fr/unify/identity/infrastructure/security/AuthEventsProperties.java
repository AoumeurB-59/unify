package fr.unify.identity.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Paramètres du canal interne des événements d'authentification Keycloak. Le secret de service
 * provient de l'environnement ({@code UNIFY_AUTH_EVENTS_SECRET}) et n'est jamais écrit dans le code
 * source (ADR 0034).
 */
@ConfigurationProperties(prefix = "unify.auth-events")
public record AuthEventsProperties(String secret) {}
