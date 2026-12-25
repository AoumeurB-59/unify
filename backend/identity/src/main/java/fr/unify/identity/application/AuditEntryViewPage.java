package fr.unify.identity.application;

import java.util.List;
import java.util.Objects;

/** Page d'écritures du journal d'audit enrichies du nom de leur acteur. */
public record AuditEntryViewPage(
    List<AuditEntryView> items, int page, int size, long totalElements, int totalPages) {

  public AuditEntryViewPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
