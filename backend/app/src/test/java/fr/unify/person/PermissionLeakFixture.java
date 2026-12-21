package fr.unify.person;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.domain.Permission;

/** Fixture de test : utilise volontairement une permission déclarée par un autre contexte. */
public final class PermissionLeakFixture {

  private PermissionLeakFixture() {}

  public static Permission leaked() {
    return IdentityPermissions.ACCOUNT_READ;
  }
}
