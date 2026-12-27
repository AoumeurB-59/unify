package fr.unify.identity.application;

/** Signale qu'aucun thème du design system ne correspond à la clé demandée. */
public final class DesignSystemThemeNotFoundException extends RuntimeException {

  private final String key;

  public DesignSystemThemeNotFoundException(String key) {
    super("Aucun thème du design system ne correspond à la clé « " + key + " ».");
    this.key = key;
  }

  public String key() {
    return key;
  }
}
