package fr.unify.identity.application;

import fr.unify.identity.domain.EffectivePermissions;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Cas d'usage de consultation de la matrice Profil → permissions et des droits effectifs de chaque
 * Profil (ADR 0021, ADR 0043), réservé aux détenteurs de la permission {@code
 * identity/permission-matrix/READ}. Les Profils proviennent du catalogue, dans le même ordre que la
 * liste des Profils ; un code inconnu renvoie {@code 404 PROFILE_NOT_FOUND}.
 */
public final class GetPermissionMatrixUseCase {

  private final PermissionMatrixRepository matrix;
  private final ProfileRepository profiles;
  private final PermissionCatalogPort catalog;
  private final AuthorizationPort authorization;

  public GetPermissionMatrixUseCase(
      PermissionMatrixRepository matrix,
      ProfileRepository profiles,
      PermissionCatalogPort catalog,
      AuthorizationPort authorization) {
    this.matrix = Objects.requireNonNull(matrix, "matrix");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.catalog = Objects.requireNonNull(catalog, "catalog");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  public PermissionMatrixView get() {
    authorization.require(IdentityPermissions.PERMISSION_MATRIX_READ);
    List<Profile> ordered = ProfileOrdering.sorted(profiles.findAll());
    List<String> codes = ordered.stream().map(Profile::code).toList();
    Map<String, Set<Permission>> permissionsByProfile = matrix.findPermissionsByProfile(codes);
    List<ProfilePermissionsView> views = new ArrayList<>();
    for (String code : codes) {
      Set<Permission> granted = permissionsByProfile.getOrDefault(code, Set.of());
      Set<Permission> effective = EffectivePermissions.union(Set.of(code), permissionsByProfile);
      views.add(
          new ProfilePermissionsView(
              code, PermissionOrdering.sorted(granted), PermissionOrdering.sorted(effective)));
    }
    return new PermissionMatrixView(List.copyOf(views), PermissionOrdering.sorted(catalog.all()));
  }

  public EffectivePermissionsView getEffective(String code) {
    authorization.require(IdentityPermissions.PERMISSION_MATRIX_READ);
    Objects.requireNonNull(code, "code");
    profiles.findByCode(code).orElseThrow(() -> new ProfileNotFoundException(code));
    Map<String, Set<Permission>> permissionsByProfile =
        matrix.findPermissionsByProfile(Set.of(code));
    Set<Permission> effective = EffectivePermissions.union(Set.of(code), permissionsByProfile);
    return new EffectivePermissionsView(code, PermissionOrdering.sorted(effective));
  }
}
