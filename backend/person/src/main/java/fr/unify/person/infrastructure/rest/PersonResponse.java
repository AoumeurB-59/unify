package fr.unify.person.infrastructure.rest;

import fr.unify.person.domain.Person;
import java.time.LocalDate;
import java.util.UUID;

/** Représentation REST d'une Personne. */
public record PersonResponse(
    UUID id, String lastName, String firstName, LocalDate birthDate, String email, String phone) {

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
