package fr.unify.identity.application;

import java.util.List;
import java.util.Objects;

/** Signale que les champs éditables du profil sont invalides. */
public final class PersonProfileValidationException extends RuntimeException {

  private final List<PersonProfileFieldError> errors;

  public PersonProfileValidationException(List<PersonProfileFieldError> errors) {
    super("Validation du profil échouée");
    Objects.requireNonNull(errors, "errors");
    this.errors = List.copyOf(errors);
  }

  public List<PersonProfileFieldError> errors() {
    return errors;
  }
}
