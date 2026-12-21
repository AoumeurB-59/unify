package fr.unify.identity.application;

import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.util.Optional;
import java.util.Set;

/**
 * Port sortant fournissant le catalogue des permissions déclarées par les modules (ADR 0021). La
 * composition du catalogue est réalisée par le composition root, sans dépendance entre contextes.
 */
public interface PermissionCatalogPort {

  /** Toutes les permissions déclarées par les modules. */
  Set<Permission> all();

  /** Retrouve une permission déclarée par ses coordonnées, si elle appartient au catalogue. */
  default Optional<Permission> find(String module, String feature, PermissionAction action) {
    if (module == null || feature == null || action == null) {
      return Optional.empty();
    }
    return all().stream()
        .filter(permission ->
            permission.module().equals(module)
                && permission.feature().equals(feature)
                && permission.action() == action)
        .findFirst();
  }
}
