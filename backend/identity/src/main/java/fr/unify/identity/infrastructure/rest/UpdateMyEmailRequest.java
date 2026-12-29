package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.RequestEmailChange;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Corps de la demande self-service de changement d'e-mail : nouvelle adresse et langue des e-mails
 * techniques (`fr` par défaut, `ar` RTL ou `en`).
 */
@Schema(
    description =
        "Nouvelle adresse e-mail demandée. L'adresse est normalisée (espaces de début et de fin"
            + " retirés, minuscules) et validée comme à la création ; la langue des e-mails"
            + " techniques est `fr` par défaut, `ar` (RTL) ou `en`.")
public record UpdateMyEmailRequest(
    @Schema(
            description = "Nouvelle adresse e-mail (normalisée et unique).",
            format = "email",
            maxLength = 320,
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "marie.martin@example.test")
        String email,
    @Schema(
            description = "Langue des e-mails techniques (`fr`, `ar` ou `en` ; `fr` si absent).",
            allowableValues = {"fr", "ar", "en"},
            nullable = true,
            example = "fr")
        String language) {

  RequestEmailChange toCommand() {
    return new RequestEmailChange(email, language);
  }
}
