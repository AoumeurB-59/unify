package fr.unify.identity.application;

import java.util.List;
import java.util.Objects;

/** Signale que les données d'une opération sur un Profil sont invalides. */
public final class ProfileValidationException extends RuntimeException {

  private final List<ProfileFieldError> errors;

  public ProfileValidationException(List<ProfileFieldError> errors) {
    super("Données invalides pour le Profil");
    this.errors = List.copyOf(Objects.requireNonNull(errors, "errors"));
  }

  public List<ProfileFieldError> errors() {
    return errors;
  }
}
