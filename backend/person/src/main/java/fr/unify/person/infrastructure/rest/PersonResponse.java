package fr.unify.person.infrastructure.rest;

import fr.unify.person.application.PendingEmailChangeView;
import fr.unify.person.domain.Person;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Représentation REST d'une Personne. */
@Schema(description = "Représentation d'une Personne.")
public record PersonResponse(
    @Schema(format = "uuid", requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
    @Schema(description = "Nom de famille.", requiredMode = Schema.RequiredMode.REQUIRED)
        String lastName,
    @Schema(description = "Prénom.", requiredMode = Schema.RequiredMode.REQUIRED) String firstName,
    @Schema(format = "date", requiredMode = Schema.RequiredMode.REQUIRED) LocalDate birthDate,
    @Schema(format = "email", requiredMode = Schema.RequiredMode.REQUIRED) String email,
    @Schema(nullable = true, requiredMode = Schema.RequiredMode.REQUIRED) String phone,
    @Schema(
            description =
                "Adresse e-mail cible d'une demande en attente de vérification (`null` si aucune"
                    + " demande en attente).",
            format = "email",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String pendingEmail,
    @Schema(
            description =
                "Échéance de la demande de changement d'e-mail en attente (`null` si aucune"
                    + " demande en attente).",
            format = "date-time",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        Instant pendingEmailExpiresAt) {

  static PersonResponse from(Person person, PendingEmailChangeView pending) {
    return new PersonResponse(
        person.id(),
        person.lastName(),
        person.firstName(),
        person.birthDate(),
        person.email(),
        person.phone(),
        pending == null ? null : pending.pendingEmail(),
        pending == null ? null : pending.pendingEmailExpiresAt());
  }
}
