package fr.unify.identity.application;

import java.util.List;
import java.util.Objects;

/** Signale que les données d'une invitation ne respectent pas les règles de validation. */
public final class InvitationValidationException extends RuntimeException {

  private final List<InvitationFieldError> errors;

  public InvitationValidationException(List<InvitationFieldError> errors) {
    super("Données d'invitation invalides");
    this.errors = List.copyOf(Objects.requireNonNull(errors, "errors"));
  }

  public List<InvitationFieldError> errors() {
    return errors;
  }
}
