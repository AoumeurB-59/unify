package fr.unify.identity.application;

import java.util.Objects;

/** Suppression refusée d'un Profil encore porté par au moins un Compte utilisateur. */
public final class ProfileAssignedException extends RuntimeException {

  private final String profileCode;
  private final long accountCount;

  public ProfileAssignedException(String profileCode, long accountCount) {
    super(
        "Le Profil "
            + Objects.requireNonNull(profileCode, "profileCode")
            + " est porté par "
            + accountCount
            + " Compte(s) utilisateur et ne peut pas être supprimé");
    this.profileCode = profileCode;
    this.accountCount = accountCount;
  }

  public String profileCode() {
    return profileCode;
  }

  public long accountCount() {
    return accountCount;
  }
}
