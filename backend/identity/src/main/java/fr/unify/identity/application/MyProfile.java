package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Profil de l'utilisateur authentifié : son identité, son e-mail, son téléphone facultatif, son
 * éventuelle demande de changement d'e-mail en attente et ses Profils (cumulables, incluant
 * toujours le Profil self-service).
 */
public record MyProfile(
    UUID personId,
    String lastName,
    String firstName,
    LocalDate birthDate,
    String email,
    String phone,
    String pendingEmail,
    Instant pendingEmailExpiresAt,
    Set<Profile> profiles) {

  public MyProfile {
    Objects.requireNonNull(personId, "personId");
    Objects.requireNonNull(lastName, "lastName");
    Objects.requireNonNull(firstName, "firstName");
    Objects.requireNonNull(birthDate, "birthDate");
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(profiles, "profiles");
    profiles =
        profiles.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(profiles));
  }
}
