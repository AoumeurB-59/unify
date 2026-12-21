package fr.unify.identity.application;

import java.util.UUID;

/** Signale qu'une invitation déjà acceptée ne peut pas être renvoyée. */
public final class InvitationAlreadyAcceptedException extends RuntimeException {

  public InvitationAlreadyAcceptedException(UUID personId) {
    super("L'invitation du Compte utilisateur est déjà acceptée pour la Personne : " + personId);
  }
}
