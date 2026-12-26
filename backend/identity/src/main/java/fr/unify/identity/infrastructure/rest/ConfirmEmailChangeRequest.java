package fr.unify.identity.infrastructure.rest;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Corps public de confirmation d'un changement d'e-mail : le jeton reçu dans le lien de
 * vérification.
 */
@Schema(
    description =
        "Jeton de vérification reçu par e-mail. Seule son empreinte SHA-256 est comparée à la"
            + " demande en attente.")
public record ConfirmEmailChangeRequest(
    @Schema(
            description =
                "Jeton opaque reçu dans le lien de vérification (512 caractères maximum).",
            maxLength = 512,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String token) {}
