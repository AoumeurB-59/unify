package fr.unify.identity.application;

import java.util.List;
import java.util.Objects;

/** Page de modifications historisées de la matrice, enrichies du nom de leur auteur. */
public record PermissionMatrixChangeViewPage(
    List<PermissionMatrixChangeView> items,
    int page,
    int size,
    long totalElements,
    int totalPages) {

  public PermissionMatrixChangeViewPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
