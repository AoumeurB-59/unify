package fr.unify.identity.application;

import java.util.Objects;

/** Modification refusée d'un Profil entièrement figé (409 PROFILE_IMMUTABLE). */
public final class ProfileImmutableException extends RuntimeException {

  private final String profileCode;

  public ProfileImmutableException(String profileCode) {
    super("Le Profil est immuable : " + Objects.requireNonNull(profileCode, "profileCode"));
    this.profileCode = profileCode;
  }

  public String profileCode() {
    return profileCode;
  }
}
