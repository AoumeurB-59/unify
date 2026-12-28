package fr.unify.identity.application;

/** Signale qu'aucune police importée du catalogue ne correspond à la clé à supprimer. */
public final class FontNotFoundException extends RuntimeException {

  private final String key;

  public FontNotFoundException(String key) {
    super("Aucune police du catalogue ne correspond à la clé « " + key + " ».");
    this.key = key;
  }

  public String key() {
    return key;
  }
}
