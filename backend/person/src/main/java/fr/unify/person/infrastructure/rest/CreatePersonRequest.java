package fr.unify.person.infrastructure.rest;

import fr.unify.person.application.NewPerson;
import java.time.LocalDate;

/** Corps de la requête de création d'une Personne. */
public record CreatePersonRequest(
    String lastName, String firstName, LocalDate birthDate, String email, String phone) {

  NewPerson toCommand() {
    return new NewPerson(lastName, firstName, birthDate, email, phone);
  }
}
