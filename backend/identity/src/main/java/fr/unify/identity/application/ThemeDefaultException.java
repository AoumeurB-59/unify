package fr.unify.identity.application;

/** Signale que le thème par défaut du catalogue ne peut pas être supprimé. */
public final class ThemeDefaultException extends RuntimeException {

  private final String key;

  public ThemeDefaultException(String key) {
    super("Le thème par défaut « " + key + " » ne peut pas être supprimé.");
    this.key = key;
  }

  public String key() {
    return key;
  }
}
