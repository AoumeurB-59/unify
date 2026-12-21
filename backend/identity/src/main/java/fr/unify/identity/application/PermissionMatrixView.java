package fr.unify.identity.application;

import fr.unify.shared.domain.Permission;
import java.util.List;

/** Vue de la matrice Profil → permissions et du catalogue déclaré. */
public record PermissionMatrixView(
    List<ProfilePermissionsView> profiles, List<Permission> catalog) {

  public PermissionMatrixView {
    profiles = List.copyOf(profiles);
    catalog = List.copyOf(catalog);
  }
}
