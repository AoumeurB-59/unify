package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Assemble le profil self-service : identité, Profils, droits effectifs et métadonnées. */
final class MyProfileAssembler {

  private MyProfileAssembler() {}

  static MyProfile assemble(
      UserAccount account,
      PersonSummary person,
      Optional<PendingEmailChange> pending,
      ProfileRepository profiles,
      PermissionMatrixRepository permissions) {
    Map<String, Set<Permission>> matrix = permissions.findPermissionsByProfile(account.profiles());
    List<Permission> effective = PermissionOrdering.sorted(account.effectivePermissions(matrix));
    Map<String, Profile> metadata = profiles.findByCodes(account.profiles());
    List<Profile> profileDetails = ProfileOrdering.sorted(new ArrayList<>(metadata.values()));
    return new MyProfile(
        person.id(),
        person.lastName(),
        person.firstName(),
        person.birthDate(),
        person.email(),
        person.phone(),
        pending.map(PendingEmailChange::pendingEmail).orElse(null),
        pending.map(PendingEmailChange::pendingEmailExpiresAt).orElse(null),
        account.profiles(),
        effective,
        profileDetails);
  }
}
