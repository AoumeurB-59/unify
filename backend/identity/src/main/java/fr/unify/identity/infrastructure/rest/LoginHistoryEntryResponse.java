package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Événement d'authentification de l'utilisateur authentifié. */
@Schema(description = "Événement de l'historique des connexions de l'utilisateur authentifié.")
public record LoginHistoryEntryResponse(
    @Schema(format = "uuid", requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
    @Schema(format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED) Instant occurredAt,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) AuditEventType eventType,
    @Schema(
            description = "Détails techniques de l'événement (client, IP, erreur…).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Map<String, String> details) {

  static LoginHistoryEntryResponse from(AuditEntry entry) {
    return new LoginHistoryEntryResponse(
        entry.id(), entry.occurredAt(), entry.eventType(), entry.details());
  }
}
