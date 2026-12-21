package fr.unify.identity.application;

import fr.unify.shared.domain.Permission;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/** Ordre canonique d'affichage des permissions : module, fonctionnalité puis action. */
final class PermissionOrdering {

  private static final Comparator<Permission> ORDER =
      Comparator.comparing(Permission::module)
          .thenComparing(Permission::feature)
          .thenComparing(permission -> permission.action().name());

  private PermissionOrdering() {}

  static List<Permission> sorted(Collection<Permission> permissions) {
    return permissions.stream().sorted(ORDER).toList();
  }
}
