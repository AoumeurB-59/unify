package fr.unify.identity.infrastructure.rest;

import io.swagger.v3.oas.annotations.media.Schema;

/** Demande d'attribution d'un Profil supplémentaire à un Compte utilisateur. */
@Schema(description = "Profil supplémentaire à attribuer au Compte utilisateur.")
public record AssignProfileRequest(
    @Schema(
            description =
                "Code technique d'un Profil existant à attribuer ; le Profil self-service Élève /"
                    + " Adhérent est toujours détenu.",
            example = "INTERVENANT",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String profile) {}
