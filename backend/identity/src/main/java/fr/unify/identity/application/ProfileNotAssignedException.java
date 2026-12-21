package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import java.util.Objects;

/** Signale qu'un Profil demandé n'est pas attribué au Compte utilisateur. */
public final class ProfileNotAssignedException extends RuntimeException {

  public ProfileNotAssignedException(Profile profile) {
    super(
        "Le Profil n'est pas attribué au Compte utilisateur : "
            + Objects.requireNonNull(profile, "profile"));
  }
}
