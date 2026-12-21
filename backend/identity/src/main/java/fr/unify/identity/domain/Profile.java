package fr.unify.identity.domain;

/** Les cinq Profils applicatifs cumulables sur un Compte utilisateur (ADR 0021). */
public enum Profile {
  ADMINISTRATEUR(true),
  PERSONNEL_ADMINISTRATIF(true),
  INTERVENANT(false),
  ELEVE_ADHERENT(false),
  PARENT_RESPONSABLE_LEGAL(false);

  private final boolean mfaRequired;

  Profile(boolean mfaRequired) {
    this.mfaRequired = mfaRequired;
  }

  public boolean requiresMfa() {
    return mfaRequired;
  }

  /** Indique si ce Profil est le Profil self-service attribué automatiquement à tout compte. */
  public boolean isSelfService() {
    return this == ELEVE_ADHERENT;
  }
}
