package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import java.util.Objects;

/** Signale qu'un Profil demandé n'est pas attribué au Compte utilisateur. */
public final class ProfileNotAssignedException extends RuntimeException {

  private final Profile profile;

  public ProfileNotAssignedException(Profile profile) {
    super("Le Profil n'est pas attribué au Compte utilisateur : " + profile);
    this.profile = Objects.requireNonNull(profile, "profile");
  }

  public Profile profile() {
    return profile;
  }
}
