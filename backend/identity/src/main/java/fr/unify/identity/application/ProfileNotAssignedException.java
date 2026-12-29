package fr.unify.identity.application;

import java.util.Objects;

/** Signale qu'un Profil demandé n'est pas attribué au Compte utilisateur. */
public final class ProfileNotAssignedException extends RuntimeException {

  public ProfileNotAssignedException(String profile) {
    super(
        "Le Profil n'est pas attribué au Compte utilisateur : "
            + Objects.requireNonNull(profile, "profile"));
  }
}
