package fr.unify.identity.domain;

import java.util.Collection;
import java.util.Objects;

/**
 * Règle de MFA obligatoire par Profil (ADR 0034) : obligatoire pour l'Administrateur et le
 * Personnel administratif, facultative pour les autres Profils. Les Profils d'un compte étant
 * cumulables, la règle s'applique à l'union des Profils.
 */
public final class MfaPolicy {

  private MfaPolicy() {}

  public static boolean requiresMfa(Collection<Profile> profiles) {
    Objects.requireNonNull(profiles, "profiles");
    return profiles.stream().filter(Objects::nonNull).anyMatch(Profile::requiresMfa);
  }
}
