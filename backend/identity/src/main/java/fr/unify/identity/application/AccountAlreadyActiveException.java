package fr.unify.identity.application;

import java.util.UUID;

/** Signale qu'un Compte utilisateur déjà actif ne peut pas être réactivé à nouveau. */
public final class AccountAlreadyActiveException extends RuntimeException {

  public AccountAlreadyActiveException(UUID personId) {
    super("Le Compte utilisateur est déjà actif pour la Personne : " + personId);
  }
}
