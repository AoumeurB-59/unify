package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import java.util.List;
import java.util.Objects;

/** Droits effectifs d'un Profil donné, triés de façon déterministe. */
public record EffectivePermissionsView(Profile profile, List<Permission> effectivePermissions) {

  public EffectivePermissionsView {
    Objects.requireNonNull(profile, "profile");
    effectivePermissions = List.copyOf(effectivePermissions);
  }
}
