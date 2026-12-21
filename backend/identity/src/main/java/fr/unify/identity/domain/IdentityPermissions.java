package fr.unify.identity.domain;

import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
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

  private IdentityPermissions() {}

  /** Toutes les permissions déclarées par le module {@code identity}. */
  public static Set<Permission> all() {
    return Set.of(ACCOUNT_READ, ACCOUNT_CREATE, ACCOUNT_UPDATE, ACCOUNT_DELETE, AUDIT_READ);
  }
}
