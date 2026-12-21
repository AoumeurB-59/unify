package fr.unify.identity.domain;

import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.util.Objects;
import java.util.Set;

/** Catalogue des permissions déclarées par le module {@code identity} (ADR 0021). */
public final class IdentityPermissions {

  public static final Permission ACCOUNT_READ =
      new Permission("identity", "account", PermissionAction.READ);
  public static final Permission ACCOUNT_CREATE =
      new Permission("identity", "account", PermissionAction.CREATE);
  public static final Permission ACCOUNT_UPDATE =
      new Permission("identity", "account", PermissionAction.UPDATE);
  public static final Permission ACCOUNT_DELETE =
      new Permission("identity", "account", PermissionAction.DELETE);
  public static final Permission AUDIT_READ =
      new Permission("identity", "audit", PermissionAction.READ);
  public static final Permission PERMISSION_MATRIX_READ =
      new Permission("identity", "permission-matrix", PermissionAction.READ);
  public static final Permission PERMISSION_MATRIX_UPDATE =
      new Permission("identity", "permission-matrix", PermissionAction.UPDATE);

  private IdentityPermissions() {}

  /** Toutes les permissions déclarées par le module {@code identity}. */
  public static Set<Permission> all() {
    return Set.of(
        ACCOUNT_READ,
        ACCOUNT_CREATE,
        ACCOUNT_UPDATE,
        ACCOUNT_DELETE,
        AUDIT_READ,
        PERMISSION_MATRIX_READ,
        PERMISSION_MATRIX_UPDATE);
  }

  /**
   * Indique si une permission est nécessaire au fonctionnement du module {@code identity} et ne
   * peut donc pas être retirée de la matrice des permissions.
   */
  public static boolean isProtected(Permission permission) {
    Objects.requireNonNull(permission, "permission");
    return all().contains(permission);
  }
}
