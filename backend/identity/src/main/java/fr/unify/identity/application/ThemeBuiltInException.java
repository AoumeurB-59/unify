package fr.unify.identity.application;

/** Signale qu'un thème livré avec l'application ne peut pas être supprimé. */
public final class ThemeBuiltInException extends RuntimeException {

  private final String key;

  public ThemeBuiltInException(String key) {
    super("Le thème livré « " + key + " » ne peut pas être supprimé.");
    this.key = key;
  }

  public String key() {
    return key;
  }
}
