package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import java.util.Comparator;
import java.util.List;

/**
 * Ordre canonique du catalogue des Profils : les cinq Profils intégrés dans leur ordre canonique,
 * puis les Profils personnalisés par date de création (à égalité, par code).
 */
final class ProfileOrdering {

  private static final Comparator<Profile> ORDER =
      Comparator.comparingInt(ProfileOrdering::canonicalIndex)
          .thenComparing(Profile::createdAt)
          .thenComparing(Profile::code);

  private ProfileOrdering() {}

  static List<Profile> sorted(List<Profile> profiles) {
    return profiles.stream().sorted(ORDER).toList();
  }

  private static int canonicalIndex(Profile profile) {
    int index = Profile.CANONICAL_CODES.indexOf(profile.code());
    return index < 0 ? Integer.MAX_VALUE : index;
  }
}
