package fr.unify.identity.application;

/** Signale qu'aucun Compte utilisateur ne correspond au sujet ou à la Personne demandée. */
public final class AccountNotFoundException extends RuntimeException {

  public AccountNotFoundException(String subject) {
    super("Aucun Compte utilisateur pour le sujet : " + subject);
  }

  public AccountNotFoundException(java.util.UUID personId) {
    super("Aucun Compte utilisateur pour la Personne : " + personId);
  }
}
