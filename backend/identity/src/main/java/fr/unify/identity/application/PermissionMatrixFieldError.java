package fr.unify.identity.application;

/** Erreur de validation d'un paramètre de consultation de la matrice des permissions. */
public record PermissionMatrixFieldError(String field, String code) {

  public static final String OUT_OF_RANGE = "OUT_OF_RANGE";

  public PermissionMatrixFieldError {
    if (field == null || field.isBlank()) {
      throw new IllegalArgumentException("Le champ d'une erreur de matrice ne peut pas être vide");
    }
    if (code == null || code.isBlank()) {
      throw new IllegalArgumentException("Le code d'une erreur de matrice ne peut pas être vide");
    }
  }
}
