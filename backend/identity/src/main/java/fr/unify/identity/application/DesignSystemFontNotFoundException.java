package fr.unify.identity.application;

/** Signale qu'aucune police importée du design system ne correspond à la clé demandée. */
public final class DesignSystemFontNotFoundException extends RuntimeException {

  private final String key;

  public DesignSystemFontNotFoundException(String key) {
    super("Aucune police du design system ne correspond à la clé « " + key + " ».");
    this.key = key;
  }

  public String key() {
    return key;
  }
}
