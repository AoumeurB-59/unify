package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.domain.Profile;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Demande d'invitation d'un Compte utilisateur avec le choix des Profils. */
@Schema(description = "Profils attribués au Compte utilisateur invité.")
public record InviteUserAccountRequest(
    @Schema(
            description =
                "Un ou plusieurs Profils cumulables parmi les cinq Profils applicatifs ; le Profil"
                    + " self-service Élève / Adhérent est ajouté automatiquement.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<Profile> profiles) {}
