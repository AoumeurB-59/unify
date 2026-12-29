package fr.unify.identity.domain;

import java.util.Collection;
import java.util.Objects;

/**
 * Règle de MFA obligatoire évaluée sur les métadonnées des Profils portés par un Compte utilisateur
 * (ADR 0034, ADR 0043) : le MFA est obligatoire dès qu'au moins un Profil détenu porte {@code
 * mfaRequired}. Les Profils d'un compte étant cumulables, la règle s'applique à l'union des
 * Profils.
 */
public final class MfaPolicy {

  private MfaPolicy() {}

  public static boolean requiresMfa(Collection<Profile> profiles) {
    Objects.requireNonNull(profiles, "profiles");
    return profiles.stream().filter(Objects::nonNull).anyMatch(Profile::mfaRequired);
  }
}
