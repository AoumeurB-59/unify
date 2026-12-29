package fr.unify.identity.domain;

/** Variantes de badge du design system disponibles pour un Profil (ADR 0043). */
public enum ProfileColor {
  NEUTRAL("neutral"),
  PRIMARY("primary"),
  INFO("info"),
  SUCCESS("success"),
  WARNING("warning"),
  DANGER("danger");

  private final String value;

  ProfileColor(String value) {
    this.value = value;
  }

  /** Valeur exposée par l'API et stockée en base. */
  public String value() {
    return value;
  }

  /** Retrouve une variante par sa valeur d'API, en refusant toute valeur hors palette. */
  public static ProfileColor fromValue(String value) {
    for (ProfileColor color : values()) {
      if (color.value.equals(value)) {
        return color;
      }
    }
    throw new IllegalArgumentException("Couleur de Profil inconnue : " + value);
  }
}
