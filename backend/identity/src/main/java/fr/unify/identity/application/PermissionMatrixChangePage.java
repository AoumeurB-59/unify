package fr.unify.identity.application;

import fr.unify.identity.domain.PermissionMatrixChange;
import java.util.List;

/** Page d'entrées de l'historique des modifications de la matrice des permissions. */
public record PermissionMatrixChangePage(
    List<PermissionMatrixChange> items, int page, int size, long totalElements, int totalPages) {

  public PermissionMatrixChangePage {
    items = List.copyOf(items);
  }
}
