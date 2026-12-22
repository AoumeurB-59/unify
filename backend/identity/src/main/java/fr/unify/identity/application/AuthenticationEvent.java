package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import java.time.Instant;
import java.util.Map;

/**
 * Événement d'authentification reçu du listener SPI Keycloak (ADR 0034) : type normalisé, sujet
 * Keycloak {@code sub} éventuel (absent pour une tentative sur un compte inconnu), heure de
 * l'événement et détails techniques non sensibles.
 */
public record AuthenticationEvent(
    String eventId,
    AuditEventType eventType,
    String subject,
    Instant occurredAt,
    Map<String, String> details) {}
