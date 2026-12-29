package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Profil de l'utilisateur authentifié : son identité, son e-mail, son téléphone facultatif, son
 * éventuelle demande de changement d'e-mail en attente, les codes de ses Profils (cumulables,
 * incluant toujours le Profil self-service), ses permissions effectives et les métadonnées
 * d'affichage de ses Profils.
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
    Set<String> profiles,
    List<Permission> effectivePermissions,
    List<Profile> profileDetails) {

  public MyProfile {
    Objects.requireNonNull(personId, "personId");
    Objects.requireNonNull(lastName, "lastName");
    Objects.requireNonNull(firstName, "firstName");
    Objects.requireNonNull(birthDate, "birthDate");
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(profiles, "profiles");
    Objects.requireNonNull(effectivePermissions, "effectivePermissions");
    Objects.requireNonNull(profileDetails, "profileDetails");
    profiles =
        profiles.isEmpty() ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(profiles));
    effectivePermissions = List.copyOf(effectivePermissions);
    profileDetails = List.copyOf(profileDetails);
  }
}
