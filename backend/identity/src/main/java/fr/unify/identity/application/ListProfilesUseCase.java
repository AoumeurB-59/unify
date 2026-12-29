package fr.unify.identity.application;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.shared.application.AuthorizationPort;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Cas d'usage de consultation du catalogue des Profils (ADR 0043), réservé aux détenteurs de la
 * permission {@code identity/profile/READ}. Les Profils intégrés sont ordonnés canoniquement, puis
 * les Profils personnalisés par date de création.
 */
public final class ListProfilesUseCase {

  private final ProfileRepository profiles;
  private final UserAccountRepository accounts;
  private final AuthorizationPort authorization;

  public ListProfilesUseCase(
      ProfileRepository profiles, UserAccountRepository accounts, AuthorizationPort authorization) {
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  public List<ProfileView> list() {
    authorization.require(IdentityPermissions.PROFILE_READ);
    Map<String, Long> counts = accounts.countAccountsByProfile();
    List<Profile> ordered = ProfileOrdering.sorted(profiles.findAll());
    return ordered.stream()
        .map(profile -> new ProfileView(profile, counts.getOrDefault(profile.code(), 0L)))
        .toList();
  }
}
