package fr.unify.identity.domain;

import java.util.List;

/** Signale des champs invalides dans une demande de changement d'e-mail. */
public final class EmailChangeRequestValidationException extends RuntimeException {

  private final List<EmailChangeRequestFieldError> errors;

  public EmailChangeRequestValidationException(List<EmailChangeRequestFieldError> errors) {
    super("La demande de changement d'e-mail contient des champs invalides");
    this.errors = List.copyOf(errors);
  }

  public List<EmailChangeRequestFieldError> errors() {
    return errors;
  }
}
