package fr.unify.identity.application;

import java.util.List;

/** Signale des paramètres de consultation du journal d'audit invalides (400 VALIDATION_ERROR). */
public final class AuditValidationException extends RuntimeException {

  private final List<AuditFieldError> errors;

  public AuditValidationException(List<AuditFieldError> errors) {
    super("La requête contient des champs invalides.");
    this.errors = List.copyOf(errors);
  }

  public List<AuditFieldError> errors() {
    return errors;
  }
}
