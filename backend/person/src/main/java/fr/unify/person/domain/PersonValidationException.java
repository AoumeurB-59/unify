package fr.unify.person.domain;

import java.util.List;

/** Signale qu'une Personne ou une requête la concernant porte des champs invalides. */
public final class PersonValidationException extends RuntimeException {

  private final List<PersonFieldError> errors;

  public PersonValidationException(List<PersonFieldError> errors) {
    super("Validation de la Personne échouée");
    this.errors = List.copyOf(errors);
  }

  public List<PersonFieldError> errors() {
    return errors;
  }
}
