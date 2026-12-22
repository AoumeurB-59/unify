package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

final class FakeAuditLogRepository implements AuditLogRepository {

  private final List<AuditEntry> entries = new ArrayList<>();
  private final AuditPageResult searchResult;
  private AuditLogQuery lastQuery;
  private String lastAuthenticationPseudonym;
  private int lastAuthenticationPage;
  private int lastAuthenticationSize;
  private int lockCount;

  FakeAuditLogRepository() {
    this(null);
  }

  FakeAuditLogRepository(AuditPageResult searchResult) {
    this.searchResult = searchResult;
  }

  void add(AuditEntry entry) {
    entries.add(entry);
  }

  List<AuditEntry> entries() {
    return List.copyOf(entries);
  }

  AuditLogQuery lastQuery() {
    return lastQuery;
  }

  String lastAuthenticationPseudonym() {
    return lastAuthenticationPseudonym;
  }

  int lastAuthenticationPage() {
    return lastAuthenticationPage;
  }

  int lastAuthenticationSize() {
    return lastAuthenticationSize;
  }

  int lockCount() {
    return lockCount;
  }

  @Override
  public void lockForAppend() {
    lockCount++;
  }

  @Override
  public Optional<AuditEntry> findLast() {
    return entries.stream().max(Comparator.comparingLong(AuditEntry::sequence));
  }

  @Override
  public AuditEntry append(AuditEntry entry) {
    long nextSequence = entries.stream().mapToLong(AuditEntry::sequence).max().orElse(0L) + 1L;
    AuditEntry stored = entry.withSequence(nextSequence);
    entries.add(stored);
    return stored;
  }

  @Override
  public AuditPageResult search(AuditLogQuery query) {
    lastQuery = query;
    if (searchResult != null) {
      return searchResult;
    }
    return new AuditPageResult(List.of(), query.page(), query.size(), 0, 0);
  }

  @Override
  public AuditPageResult searchAuthenticationEvents(String personPseudonym, int page, int size) {
    lastAuthenticationPseudonym = personPseudonym;
    lastAuthenticationPage = page;
    lastAuthenticationSize = size;
    List<AuditEntry> matching =
        entries.stream()
            .filter(entry -> personPseudonym.equals(entry.personPseudonym()))
            .filter(entry -> entry.eventType().isAuthenticationEvent())
            .sorted(Comparator.comparingLong(AuditEntry::sequence).reversed())
            .toList();
    int from = Math.min(page * size, matching.size());
    int to = Math.min(from + size, matching.size());
    List<AuditEntry> items = matching.subList(from, to);
    int totalPages = size == 0 ? 0 : (int) ((matching.size() + size - 1) / size);
    return new AuditPageResult(items, page, size, matching.size(), totalPages);
  }

  @Override
  public List<AuditEntry> findAllOrderedBySequence() {
    return entries.stream().sorted(Comparator.comparingLong(AuditEntry::sequence)).toList();
  }
}
