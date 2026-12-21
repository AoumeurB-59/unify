package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;
import java.util.List;

/** Page d'entrées du journal d'audit. */
public record AuditPageResult(
    List<AuditEntry> items, int page, int size, long totalElements, int totalPages) {

  public AuditPageResult {
    items = List.copyOf(items);
  }
}
