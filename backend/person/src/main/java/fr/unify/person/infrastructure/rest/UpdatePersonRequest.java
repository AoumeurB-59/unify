package fr.unify.person.infrastructure.rest;

import fr.unify.person.application.UpdatePerson;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/** Corps de la requête de modification des champs éditables d'une Personne. */
@Schema(
    description =
        "Champs modifiables d'une Personne. L'e-mail et l'identifiant ne sont jamais modifiés,"
            + " même s'ils sont présents dans le corps.")
public record UpdatePersonRequest(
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
            description = "Date de naissance (ISO 8601, non future).",
            format = "date",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "1990-05-12")
        LocalDate birthDate,
    @Schema(
            description =
                "Téléphone facultatif (espaces retirés ; absent, `null` ou vide efface la"
                    + " coordonnée), composé de 8 à 15 chiffres avec indicatif `+` optionnel en"
                    + " tête et séparateurs espace, point, tiret ou parenthèses.",
            maxLength = 40,
            nullable = true,
            example = "+33 6 12 34 56 78")
        String phone) {

  UpdatePerson toCommand() {
    return new UpdatePerson(lastName, firstName, birthDate, phone);
  }
}
