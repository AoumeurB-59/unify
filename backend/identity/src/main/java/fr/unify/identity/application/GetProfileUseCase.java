package fr.unify.identity.application;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Objects;

/**
 * Cas d'usage de consultation du détail d'un Profil par son code (ADR 0043), réservé aux détenteurs
 * de la permission {@code identity/profile/READ}. Un code inconnu renvoie {@code 404
 * PROFILE_NOT_FOUND}.
 */
public final class GetProfileUseCase {

  private final ProfileRepository profiles;
  private final UserAccountRepository accounts;
  private final AuthorizationPort authorization;

  public GetProfileUseCase(
      ProfileRepository profiles, UserAccountRepository accounts, AuthorizationPort authorization) {
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  public ProfileView get(String code) {
    authorization.require(IdentityPermissions.PROFILE_READ);
    Objects.requireNonNull(code, "code");
    Profile profile =
        profiles.findByCode(code).orElseThrow(() -> new ProfileNotFoundException(code));
    long count = accounts.countAccountsByProfile().getOrDefault(profile.code(), 0L);
    return new ProfileView(profile, count);
  }
}
