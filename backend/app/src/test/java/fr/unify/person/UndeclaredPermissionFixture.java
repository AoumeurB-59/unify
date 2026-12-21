package fr.unify.person;

import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;

/** Fixture de test : construit une permission hors du catalogue du contexte. */
public final class UndeclaredPermissionFixture {

  private UndeclaredPermissionFixture() {}

  public static Permission undeclared() {
    return new Permission("person", "person", PermissionAction.EXPORT);
  }
}
