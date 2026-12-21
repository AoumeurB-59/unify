package fr.unify.identity.application;

import java.util.UUID;

/** Signale qu'une Personne possède déjà un Compte utilisateur (au plus un compte par Personne). */
public final class UserAccountAlreadyExistsForPersonException extends RuntimeException {

  public UserAccountAlreadyExistsForPersonException(UUID personId) {
    super("Un Compte utilisateur existe déjà pour la Personne : " + personId);
  }
}
