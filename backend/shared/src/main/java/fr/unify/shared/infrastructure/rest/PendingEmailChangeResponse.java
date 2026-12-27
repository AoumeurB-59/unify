package fr.unify.shared.infrastructure.rest;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Représentation REST d'une demande de changement d'e-mail en attente de vérification. */
@Schema(
    description =
        "Demande de changement d'e-mail en attente : adresse cible et échéance de vérification."
            + " Tant que la nouvelle adresse n'est pas vérifiée, l'adresse actuelle reste active.")
public record PendingEmailChangeResponse(
    @Schema(
            description = "Adresse e-mail cible normalisée, en attente de vérification.",
            format = "email",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String pendingEmail,
    @Schema(
            description = "Échéance de vérification (création de la demande + 24 heures).",
            format = "date-time",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Instant pendingEmailExpiresAt) {}
