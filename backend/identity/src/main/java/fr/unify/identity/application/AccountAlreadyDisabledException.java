package fr.unify.identity.application;

import java.util.UUID;

/** Signale qu'un Compte utilisateur déjà désactivé ne peut pas être désactivé à nouveau. */
public final class AccountAlreadyDisabledException extends RuntimeException {

  public AccountAlreadyDisabledException(UUID personId) {
    super("Le Compte utilisateur est déjà désactivé pour la Personne : " + personId);
  }
}
