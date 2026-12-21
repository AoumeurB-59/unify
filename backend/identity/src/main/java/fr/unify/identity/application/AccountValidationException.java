package fr.unify.identity.application;

import java.util.List;
import java.util.Objects;

/** Signale que les données d'une opération sur un Compte utilisateur sont invalides. */
public final class AccountValidationException extends RuntimeException {

  private final List<AccountFieldError> errors;

  public AccountValidationException(List<AccountFieldError> errors) {
    super("Données invalides pour le Compte utilisateur");
    this.errors = List.copyOf(Objects.requireNonNull(errors, "errors"));
  }

  public List<AccountFieldError> errors() {
    return errors;
  }
}
