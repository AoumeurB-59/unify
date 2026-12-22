package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.AuthenticationEvent;
import fr.unify.identity.domain.AuditEventType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;

/** Événement d'authentification transmis par le listener SPI Keycloak (ADR 0034). */
@Schema(description = "Événement d'authentification émis par Keycloak.")
public record AuthenticationEventRequest(
    @Schema(description = "Identifiant de l'événement Keycloak (corrélation et traçabilité).")
        String eventId,
    @Schema(
            description = "Type d'événement d'audit d'authentification.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        AuditEventType eventType,
    @Schema(description = "Sujet Keycloak sub de la Personne concernée, absent si inconnue.")
        String subject,
    @Schema(description = "Heure de l'événement côté Keycloak.", format = "date-time")
        Instant occurredAt,
    @Schema(description = "Détails techniques non sensibles (client, IP, erreur, méthode…).")
        Map<String, String> details) {

  AuthenticationEvent toEvent() {
    return new AuthenticationEvent(eventId, eventType, subject, occurredAt, details);
  }
}
