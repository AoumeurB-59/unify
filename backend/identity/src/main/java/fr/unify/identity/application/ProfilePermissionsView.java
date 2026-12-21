package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import java.util.List;
import java.util.Objects;

/** Permissions accordées à un Profil et ses droits effectifs, triés de façon déterministe. */
public record ProfilePermissionsView(
    Profile profile, List<Permission> permissions, List<Permission> effectivePermissions) {

  public ProfilePermissionsView {
    Objects.requireNonNull(profile, "profile");
    permissions = List.copyOf(permissions);
    effectivePermissions = List.copyOf(effectivePermissions);
  }
}
