package fr.unify.person;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.domain.Permission;
import java.util.Set;

/** Fixture de test : appelle le catalogue de permissions d'un autre contexte. */
public final class CatalogMethodLeakFixture {

  private CatalogMethodLeakFixture() {}

  public static Set<Permission> leaked() {
    return IdentityPermissions.all();
  }
}
