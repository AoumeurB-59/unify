package fr.unify.identity.application;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Identité civile, e-mail et téléphone d'une Personne, vus par le contexte identité (sans le
 * coupler à Person). Le téléphone est facultatif ({@code null} s'il n'est pas renseigné).
 */
public record PersonSummary(
    UUID id, String lastName, String firstName, LocalDate birthDate, String email, String phone) {

  public PersonSummary(
      UUID id, String lastName, String firstName, LocalDate birthDate, String email) {
    this(id, lastName, firstName, birthDate, email, null);
  }
}
