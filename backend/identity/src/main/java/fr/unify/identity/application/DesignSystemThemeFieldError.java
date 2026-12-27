package fr.unify.identity.application;

/** Erreur de validation d'un champ de la demande d'import d'un thème du design system. */
public record DesignSystemThemeFieldError(String field, String code) {

  public static final String LABEL = "label";
  public static final String CONFIG = "config";

  public static final String REQUIRED = "REQUIRED";
  public static final String TOO_LONG = "TOO_LONG";
  public static final String INVALID_THEME_CONFIG = "INVALID_THEME_CONFIG";
  public static final String UNSUPPORTED_SCHEMA_VERSION = "UNSUPPORTED_SCHEMA_VERSION";

  public DesignSystemThemeFieldError {
    if (field == null || field.isBlank()) {
      throw new IllegalArgumentException("Le champ d'une erreur de thème ne peut pas être vide");
    }
    if (code == null || code.isBlank()) {
      throw new IllegalArgumentException("Le code d'une erreur de thème ne peut pas être vide");
    }
  }
}
