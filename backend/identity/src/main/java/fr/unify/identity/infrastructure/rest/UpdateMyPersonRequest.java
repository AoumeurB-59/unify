package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.UpdateMyPerson;
import io.swagger.v3.oas.annotations.media.Schema;

/** Corps de la requête de modification self-service du profil (nom, prénom, téléphone). */
@Schema(
    description =
        "Champs éditables du profil. La date de naissance et l'e-mail ne sont jamais modifiés, même"
            + " s'ils sont présents dans le corps ; aucun identifiant de Personne n'est accepté.")
public record UpdateMyPersonRequest(
    @Schema(
            description = "Nom de famille (espaces de début et de fin retirés).",
            maxLength = 200,
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Dupont")
        String lastName,
    @Schema(
            description = "Prénom (espaces de début et de fin retirés).",
            maxLength = 200,
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "Marie")
        String firstName,
    @Schema(
            description =
                "Téléphone facultatif (espaces retirés ; absent, `null` ou vide efface la"
                    + " coordonnée).",
            maxLength = 40,
            nullable = true,
            example = "+33 6 12 34 56 78")
        String phone) {

  UpdateMyPerson toCommand() {
    return new UpdateMyPerson(lastName, firstName, phone);
  }
}
