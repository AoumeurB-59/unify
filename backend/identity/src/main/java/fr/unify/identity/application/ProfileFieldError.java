package fr.unify.identity.application;

/** Erreur de validation d'un champ d'une opération de gestion des Profils. */
public record ProfileFieldError(String field, String code) {

  public static final String NAME_FR = "nameFr";
  public static final String NAME_AR = "nameAr";
  public static final String NAME_EN = "nameEn";
  public static final String DESCRIPTION_FR = "descriptionFr";
  public static final String DESCRIPTION_AR = "descriptionAr";
  public static final String DESCRIPTION_EN = "descriptionEn";
  public static final String COLOR = "color";

  public static final String REQUIRED = "REQUIRED";
  public static final String TOO_LONG = "TOO_LONG";
  public static final String INVALID_COLOR = "INVALID_COLOR";
  public static final String NAME_ALREADY_EXISTS = "NAME_ALREADY_EXISTS";

  public ProfileFieldError {
    if (field == null || field.isBlank()) {
      throw new IllegalArgumentException("Le champ d'une erreur de Profil ne peut pas être vide");
    }
    if (code == null || code.isBlank()) {
      throw new IllegalArgumentException("Le code d'une erreur de Profil ne peut pas être vide");
    }
  }
}
