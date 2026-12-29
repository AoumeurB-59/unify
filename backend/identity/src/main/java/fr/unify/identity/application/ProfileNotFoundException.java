package fr.unify.identity.application;

import java.util.Objects;

/** Code de Profil inconnu (404 PROFILE_NOT_FOUND). */
public final class ProfileNotFoundException extends RuntimeException {

  private final String profileCode;

  public ProfileNotFoundException(String profileCode) {
    super("Profil introuvable : " + Objects.requireNonNull(profileCode, "profileCode"));
    this.profileCode = profileCode;
  }

  public String profileCode() {
    return profileCode;
  }
}
