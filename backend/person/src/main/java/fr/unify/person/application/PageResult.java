package fr.unify.person.application;

import java.util.List;

/** Page de résultats d'une liste métier. */
public record PageResult<T>(List<T> items, int page, int size, long totalElements, int totalPages) {

  public PageResult {
    items = List.copyOf(items);
  }
}
