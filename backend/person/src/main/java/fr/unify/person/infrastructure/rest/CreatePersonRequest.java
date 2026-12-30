package fr.unify.person.infrastructure.rest;

import fr.unify.person.application.NewPerson;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/** Corps de la requête de création d'une Personne. */
@Schema(description = "Données de création d'une Personne.")
public record CreatePersonRequest(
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
            description = "E-mail normalisé en minuscules et unique.",
            format = "email",
            maxLength = 320,
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "marie.dupont@example.test")
        String email,
    @Schema(
            description =
                "Téléphone facultatif (chaîne vide ou absente équivaut à absent), composé de 8 à"
                    + " 15 chiffres avec indicatif `+` optionnel en tête et séparateurs espace,"
                    + " point, tiret ou parenthèses.",
            maxLength = 40,
            nullable = true,
            example = "+33 6 12 34 56 78")
        String phone) {

  NewPerson toCommand() {
    return new NewPerson(lastName, firstName, birthDate, email, phone);
  }
}
