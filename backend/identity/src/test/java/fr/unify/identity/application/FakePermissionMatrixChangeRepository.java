package fr.unify.identity.application;

import fr.unify.identity.domain.PermissionMatrixChange;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class FakePermissionMatrixChangeRepository implements PermissionMatrixChangeRepository {

  private final List<PermissionMatrixChange> changes = new ArrayList<>();
  private PermissionMatrixChangePage searchResult;
  private int lastPage = -1;
  private int lastSize = -1;

  void add(PermissionMatrixChange change) {
    changes.add(change);
  }

  void returnSearchResult(PermissionMatrixChangePage searchResult) {
    this.searchResult = searchResult;
  }

  List<PermissionMatrixChange> changes() {
    return List.copyOf(changes);
  }

  int lastPage() {
    return lastPage;
  }

  int lastSize() {
    return lastSize;
  }

  @Override
  public PermissionMatrixChange append(PermissionMatrixChange change) {
    PermissionMatrixChange stored = change.withSequence(changes.size() + 1L);
    changes.add(stored);
    return stored;
  }

  @Override
  public PermissionMatrixChangePage search(int page, int size) {
    lastPage = page;
    lastSize = size;
    if (searchResult != null) {
      return searchResult;
    }
    List<PermissionMatrixChange> descending =
        changes.stream()
            .sorted(Comparator.comparingLong(PermissionMatrixChange::sequence).reversed())
            .toList();
    int from = Math.min(page * size, descending.size());
    int to = Math.min(from + size, descending.size());
    long total = descending.size();
    int totalPages = size == 0 ? 0 : (int) ((total + size - 1) / size);
    return new PermissionMatrixChangePage(
        descending.subList(from, to), page, size, total, totalPages);
  }

  @Override
  public List<PermissionMatrixChange> findAllOrderedBySequence() {
    return changes.stream()
        .sorted(Comparator.comparingLong(PermissionMatrixChange::sequence))
        .toList();
  }
}
