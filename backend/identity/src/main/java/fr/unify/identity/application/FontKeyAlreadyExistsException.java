package fr.unify.identity.application;

/** Signale qu'une police du catalogue porte déjà la clé demandée. */
public final class FontKeyAlreadyExistsException extends RuntimeException {

  private final String key;

  public FontKeyAlreadyExistsException(String key) {
    super("Une police du catalogue utilise déjà la clé « " + key + " ».");
    this.key = key;
  }

  public String key() {
    return key;
  }
}
