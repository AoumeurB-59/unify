package fr.unify.identity.application;

/** Signale qu'une police importée est référencée par au moins un thème du catalogue. */
public final class FontInUseException extends RuntimeException {

  private final String key;

  public FontInUseException(String key) {
    super(
        "La police « "
            + key
            + " » est référencée par au moins un thème et ne peut pas être supprimée.");
    this.key = key;
  }

  public String key() {
    return key;
  }
}
