package fr.unify.identity.application;

/** Signale qu'une police livrée avec l'application ne peut pas être supprimée. */
public final class FontBuiltInException extends RuntimeException {

  private final String key;

  public FontBuiltInException(String key) {
    super("La police livrée « " + key + " » ne peut pas être supprimée.");
    this.key = key;
  }

  public String key() {
    return key;
  }
}
