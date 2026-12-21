package fr.unify.identity.application;

/** Erreur de validation d'un paramètre de consultation du journal d'audit. */
public record AuditFieldError(String field, String code) {

  public static final String OUT_OF_RANGE = "OUT_OF_RANGE";
  public static final String INVALID_PERIOD = "INVALID_PERIOD";

  public AuditFieldError {
    if (field == null || field.isBlank()) {
      throw new IllegalArgumentException("Le champ d'une erreur d'audit ne peut pas être vide");
    }
    if (code == null || code.isBlank()) {
      throw new IllegalArgumentException("Le code d'une erreur d'audit ne peut pas être vide");
    }
  }
}
