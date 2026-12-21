package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.domain.Profile;
import io.swagger.v3.oas.annotations.media.Schema;

/** Demande d'attribution d'un Profil supplémentaire à un Compte utilisateur. */
@Schema(description = "Profil supplémentaire à attribuer au Compte utilisateur.")
public record AssignProfileRequest(
    @Schema(
            description =
                "Profil applicatif à attribuer ; le Profil self-service Élève / Adhérent est"
                    + " toujours détenu.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Profile profile) {}
