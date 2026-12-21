package fr.unify.identity.application;

import java.util.List;

/** Signale des paramètres de consultation de la matrice des permissions invalides. */
public final class PermissionMatrixValidationException extends RuntimeException {

  private final List<PermissionMatrixFieldError> errors;

  public PermissionMatrixValidationException(List<PermissionMatrixFieldError> errors) {
    super("La requête contient des champs invalides.");
    this.errors = List.copyOf(errors);
  }

  public List<PermissionMatrixFieldError> errors() {
    return errors;
  }
}
