package fr.unify.identity.application;

/** Erreur de validation d'un champ de la demande d'import d'une police du design system. */
public record DesignSystemFontFieldError(String field, String code) {

  public static final String KEY = "key";
  public static final String LABEL = "label";
  public static final String CATEGORY = "category";
  public static final String FILE = "file";

  public static final String REQUIRED = "REQUIRED";
  public static final String TOO_LONG = "TOO_LONG";
  public static final String INVALID_FONT_KEY = "INVALID_FONT_KEY";
  public static final String INVALID_CATEGORY = "INVALID_CATEGORY";
  public static final String INVALID_FONT_FILE = "INVALID_FONT_FILE";
  public static final String FILE_TOO_LARGE = "FILE_TOO_LARGE";

  public DesignSystemFontFieldError {
    if (field == null || field.isBlank()) {
      throw new IllegalArgumentException("Le champ d'une erreur de police ne peut pas être vide");
    }
    if (code == null || code.isBlank()) {
      throw new IllegalArgumentException("Le code d'une erreur de police ne peut pas être vide");
    }
  }
}
