package fr.unify.identity.application;

/** Signale qu'aucun Compte utilisateur ne correspond au sujet authentifié. */
public final class AccountNotFoundException extends RuntimeException {

  public AccountNotFoundException(String subject) {
    super("Aucun Compte utilisateur pour le sujet : " + subject);
  }
}
