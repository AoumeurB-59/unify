package fr.unify.person.domain;

import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.util.Set;

/** Catalogue des permissions déclarées par le module {@code person} (ADR 0021). */
public final class PersonPermissions {

  public static final Permission READ = new Permission("person", "person", PermissionAction.READ);
  public static final Permission CREATE =
      new Permission("person", "person", PermissionAction.CREATE);

  /** Modification des champs éditables d'une Personne par un détenteur de la permission. */
  public static final Permission UPDATE =
      new Permission("person", "person", PermissionAction.UPDATE);

  /**
   * Anonymisation irréversible d'une Personne sur demande RGPD (droit à l'effacement, ADR 0027).
   */
  public static final Permission DELETE =
      new Permission("person", "person", PermissionAction.DELETE);

  private PersonPermissions() {}

  /** Toutes les permissions déclarées par le module {@code person}. */
  public static Set<Permission> all() {
    return Set.of(READ, CREATE, UPDATE, DELETE);
  }
}
