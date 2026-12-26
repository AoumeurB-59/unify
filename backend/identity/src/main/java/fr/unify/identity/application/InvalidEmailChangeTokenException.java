package fr.unify.identity.application;

/**
 * Signale qu'un jeton de confirmation de changement d'e-mail est inconnu, expiré ou déjà consommé.
 * Un seul code générique est exposé afin d'éviter toute énumération des jetons.
 */
public final class InvalidEmailChangeTokenException extends RuntimeException {

  public InvalidEmailChangeTokenException() {
    super("Le lien de confirmation est invalide, expiré ou déjà utilisé.");
  }
}
