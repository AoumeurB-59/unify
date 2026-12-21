package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import java.util.Objects;

/** Signale qu'un Profil demandé est déjà attribué au Compte utilisateur. */
public final class ProfileAlreadyAssignedException extends RuntimeException {

  private final Profile profile;

  public ProfileAlreadyAssignedException(Profile profile) {
    super("Le Profil est déjà attribué au Compte utilisateur : " + profile);
    this.profile = Objects.requireNonNull(profile, "profile");
  }

  public Profile profile() {
    return profile;
  }
}
