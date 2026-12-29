package fr.unify.identity.application;

import java.util.Objects;

/** Suppression refusée d'un Profil intégré (409 PROFILE_UNDELETABLE). */
public final class ProfileUndeletableException extends RuntimeException {

  private final String profileCode;

  public ProfileUndeletableException(String profileCode) {
    super(
        "Un Profil intégré ne peut pas être supprimé : "
            + Objects.requireNonNull(profileCode, "profileCode"));
    this.profileCode = profileCode;
  }

  public String profileCode() {
    return profileCode;
  }
}
