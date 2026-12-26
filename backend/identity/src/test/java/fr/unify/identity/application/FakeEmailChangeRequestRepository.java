package fr.unify.identity.application;

import fr.unify.identity.domain.EmailChangeRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

final class FakeEmailChangeRequestRepository implements EmailChangeRequestRepository {

  private final Map<UUID, EmailChangeRequest> requests = new LinkedHashMap<>();
  private int deletedExpiredCount;
  private int deleteExpiredCalls;

  void add(EmailChangeRequest request) {
    requests
        .values()
        .removeIf(existing ->
            existing.personId().equals(request.personId())
                || existing.newEmail().equals(request.newEmail()));
    requests.put(request.id(), request);
  }

  void addIgnoringEmailUniqueness(EmailChangeRequest request) {
    requests.values().removeIf(existing -> existing.personId().equals(request.personId()));
    requests.put(request.id(), request);
  }

  int deleteExpiredCalls() {
    return deleteExpiredCalls;
  }

  int size() {
    return requests.size();
  }

  @Override
  public EmailChangeRequest save(EmailChangeRequest request) {
    Objects.requireNonNull(request, "request");
    requests
        .values()
        .removeIf(existing ->
            existing.personId().equals(request.personId())
                || existing.newEmail().equals(request.newEmail()));
    requests.put(request.id(), request);
    return request;
  }

  @Override
  public Optional<EmailChangeRequest> findByPersonId(UUID personId) {
    return requests.values().stream()
        .filter(request -> request.personId().equals(personId))
        .findFirst();
  }

  @Override
  public Optional<EmailChangeRequest> findByNewEmail(String newEmail) {
    return requests.values().stream()
        .filter(request -> request.newEmail().equals(newEmail))
        .reduce((first, second) -> second);
  }

  @Override
  public Optional<EmailChangeRequest> findByTokenHashForUpdate(String tokenHash) {
    return requests.values().stream()
        .filter(request -> tokenHash.equals(request.tokenHash()))
        .findFirst();
  }

  @Override
  public void deleteByPersonId(UUID personId) {
    requests.values().removeIf(request -> request.personId().equals(personId));
  }

  @Override
  public int deleteExpired(Instant now) {
    deleteExpiredCalls++;
    int before = requests.size();
    requests.values().removeIf(request -> request.isExpiredAt(now));
    int removed = before - requests.size();
    deletedExpiredCount += removed;
    return removed;
  }

  int deletedExpiredCount() {
    return deletedExpiredCount;
  }
}
