package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.AuditEntryView;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Représentation REST d'une écriture d'audit. */
@Schema(description = "Écriture du journal d'audit append-only.")
public record AuditEntryResponse(
    @Schema(format = "uuid", requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
    @Schema(description = "Numéro de séquence strictement croissant dans la chaîne.", minimum = "1")
        long sequence,
    @Schema(format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED) Instant occurredAt,
    @Schema(
            description =
                "Acteur à l'origine de l'événement (sujet Keycloak, system, anonymous ou"
                    + " keycloak).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String actor,
    @Schema(
            description =
                "Prénom de l'acteur, absent s'il n'est pas rattaché à un Compte utilisateur"
                    + " existant.",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String actorFirstName,
    @Schema(
            description =
                "Nom de l'acteur, absent s'il n'est pas rattaché à un Compte utilisateur existant.",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String actorLastName,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) AuditEventType eventType,
    @Schema(
            description = "Identifiant pseudonymisé de la Personne référencée, le cas échéant.",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String personPseudonym,
    @Schema(
            description =
                "Prénom de la Personne référencée, absent si elle n'est pas renseignée ou"
                    + " introuvable.",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String personFirstName,
    @Schema(
            description =
                "Nom de la Personne référencée, absent si elle n'est pas renseignée ou"
                    + " introuvable.",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String personLastName,
    @Schema(
            description = "Identifiant de corrélation (trace OpenTelemetry ou identifiant généré).",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String correlationId,
    @Schema(
            description = "Détails structurés de l'événement.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Map<String, String> details,
    @Schema(
            description = "Hachage de l'entrée précédente (absent pour la première entrée).",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String previousHash,
    @Schema(
            description = "Hachage SHA-256 de cette entrée, chaîné au précédent.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String hash) {

  static AuditEntryResponse from(AuditEntryView view) {
    AuditEntry entry = view.entry();
    return new AuditEntryResponse(
        entry.id(),
        entry.sequence(),
        entry.occurredAt(),
        entry.actor(),
        view.actorFirstName(),
        view.actorLastName(),
        entry.eventType(),
        entry.personPseudonym(),
        view.personFirstName(),
        view.personLastName(),
        entry.correlationId(),
        entry.details(),
        entry.previousHash(),
        entry.hash());
  }
}
