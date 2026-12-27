package fr.unify.identity.application;

/** Signale qu'un thème du catalogue porte déjà le libellé demandé (comparaison sans casse). */
public final class ThemeLabelAlreadyExistsException extends RuntimeException {

  private final String label;

  public ThemeLabelAlreadyExistsException(String label) {
    super("Un thème du catalogue utilise déjà le libellé « " + label + " ».");
    this.label = label;
  }

  public String label() {
    return label;
  }
}
