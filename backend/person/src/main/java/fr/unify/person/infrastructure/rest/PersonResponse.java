package fr.unify.person.infrastructure.rest;

import fr.unify.person.domain.Person;
import io.swagger.v3.oas.annotations.media.Schema;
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
    @Schema(nullable = true, requiredMode = Schema.RequiredMode.REQUIRED) String phone) {

  static PersonResponse from(Person person) {
    return new PersonResponse(
        person.id(),
        person.lastName(),
        person.firstName(),
        person.birthDate(),
        person.email(),
        person.phone());
  }
}
