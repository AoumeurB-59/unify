package fr.unify.identity.application;

import fr.unify.identity.domain.EffectivePermissions;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Cas d'usage de consultation de la matrice Profil → permissions et des droits effectifs de chaque
 * Profil (ADR 0021), réservé aux détenteurs de la permission {@code
 * identity/permission-matrix/READ} (Administrateur au lot 1).
 */
public final class GetPermissionMatrixUseCase {

  private final PermissionMatrixRepository matrix;
  private final PermissionCatalogPort catalog;
  private final AuthorizationPort authorization;

  public GetPermissionMatrixUseCase(
      PermissionMatrixRepository matrix,
      PermissionCatalogPort catalog,
      AuthorizationPort authorization) {
    this.matrix = Objects.requireNonNull(matrix, "matrix");
    this.catalog = Objects.requireNonNull(catalog, "catalog");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  public PermissionMatrixView get() {
    authorization.require(IdentityPermissions.PERMISSION_MATRIX_READ);
    Map<Profile, Set<Permission>> permissionsByProfile =
        matrix.findPermissionsByProfile(EnumSet.allOf(Profile.class));
    List<ProfilePermissionsView> profiles = new ArrayList<>();
    for (Profile profile : Profile.values()) {
      Set<Permission> granted = permissionsByProfile.getOrDefault(profile, Set.of());
      Set<Permission> effective = EffectivePermissions.union(Set.of(profile), permissionsByProfile);
      profiles.add(
          new ProfilePermissionsView(
              profile, PermissionOrdering.sorted(granted), PermissionOrdering.sorted(effective)));
    }
    return new PermissionMatrixView(
        List.copyOf(profiles), PermissionOrdering.sorted(catalog.all()));
  }

  public EffectivePermissionsView getEffective(Profile profile) {
    authorization.require(IdentityPermissions.PERMISSION_MATRIX_READ);
    Objects.requireNonNull(profile, "profile");
    Map<Profile, Set<Permission>> permissionsByProfile =
        matrix.findPermissionsByProfile(Set.of(profile));
    Set<Permission> effective = EffectivePermissions.union(Set.of(profile), permissionsByProfile);
    return new EffectivePermissionsView(profile, PermissionOrdering.sorted(effective));
  }
}
