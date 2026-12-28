package fr.unify.identity.application;

/** Signale qu'une police du catalogue porte déjà le libellé demandé (comparaison sans casse). */
public final class FontLabelAlreadyExistsException extends RuntimeException {

  private final String label;

  public FontLabelAlreadyExistsException(String label) {
    super("Une police du catalogue utilise déjà le libellé « " + label + " ».");
    this.label = label;
  }

  public String label() {
    return label;
  }
}
