package fr.unify.identity.application;

import java.util.Objects;

/** Signale qu'un Profil demandé est déjà attribué au Compte utilisateur. */
public final class ProfileAlreadyAssignedException extends RuntimeException {

  public ProfileAlreadyAssignedException(String profile) {
    super(
        "Le Profil est déjà attribué au Compte utilisateur : "
            + Objects.requireNonNull(profile, "profile"));
  }
}
