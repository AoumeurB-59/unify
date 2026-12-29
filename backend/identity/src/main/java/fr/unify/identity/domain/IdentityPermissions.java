package fr.unify.identity.domain;

import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.util.Objects;
import java.util.Set;

/** Catalogue des permissions déclarées par le module {@code identity} (ADR 0021, ADR 0043). */
public final class IdentityPermissions {

  public static final Permission ACCOUNT_READ =
      new Permission("identity", "account", PermissionAction.READ);
  public static final Permission ACCOUNT_CREATE =
      new Permission("identity", "account", PermissionAction.CREATE);
  public static final Permission ACCOUNT_UPDATE =
      new Permission("identity", "account", PermissionAction.UPDATE);
  public static final Permission ACCOUNT_DELETE =
      new Permission("identity", "account", PermissionAction.DELETE);
  public static final Permission PROFILE_READ =
      new Permission("identity", "profile", PermissionAction.READ);
  public static final Permission PROFILE_CREATE =
      new Permission("identity", "profile", PermissionAction.CREATE);
  public static final Permission PROFILE_UPDATE =
      new Permission("identity", "profile", PermissionAction.UPDATE);
  public static final Permission PROFILE_DELETE =
      new Permission("identity", "profile", PermissionAction.DELETE);
  public static final Permission AUDIT_READ =
      new Permission("identity", "audit", PermissionAction.READ);
  public static final Permission PERMISSION_MATRIX_READ =
      new Permission("identity", "permission-matrix", PermissionAction.READ);
  public static final Permission PERMISSION_MATRIX_UPDATE =
      new Permission("identity", "permission-matrix", PermissionAction.UPDATE);
  public static final Permission DESIGN_SYSTEM_READ =
      new Permission("identity", "design-system", PermissionAction.READ);
  public static final Permission DESIGN_SYSTEM_UPDATE =
      new Permission("identity", "design-system", PermissionAction.UPDATE);

  /**
   * Permissions socle nécessaires au fonctionnement du module {@code identity}, qui ne peuvent pas
   * être retirées de la matrice des permissions. Les permissions d'administration du design system
   * sont volontairement hors de cet ensemble : elles sont retirables et attribuables à un autre
   * Profil.
   */
  private static final Set<Permission> PROTECTED =
      Set.of(
          ACCOUNT_READ,
          ACCOUNT_CREATE,
          ACCOUNT_UPDATE,
          ACCOUNT_DELETE,
          PROFILE_READ,
          PROFILE_CREATE,
          PROFILE_UPDATE,
          PROFILE_DELETE,
          AUDIT_READ,
          PERMISSION_MATRIX_READ,
          PERMISSION_MATRIX_UPDATE);

  private IdentityPermissions() {}

  /** Toutes les permissions déclarées par le module {@code identity}. */
  public static Set<Permission> all() {
    return Set.of(
        ACCOUNT_READ,
        ACCOUNT_CREATE,
        ACCOUNT_UPDATE,
        ACCOUNT_DELETE,
        PROFILE_READ,
        PROFILE_CREATE,
        PROFILE_UPDATE,
        PROFILE_DELETE,
        AUDIT_READ,
        PERMISSION_MATRIX_READ,
        PERMISSION_MATRIX_UPDATE,
        DESIGN_SYSTEM_READ,
        DESIGN_SYSTEM_UPDATE);
  }

  /**
   * Indique si une permission est nécessaire au fonctionnement du module {@code identity} et ne
   * peut donc pas être retirée de la matrice des permissions.
   */
  public static boolean isProtected(Permission permission) {
    Objects.requireNonNull(permission, "permission");
    return PROTECTED.contains(permission);
  }
}
