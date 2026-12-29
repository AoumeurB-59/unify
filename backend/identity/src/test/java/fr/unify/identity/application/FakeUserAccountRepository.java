package fr.unify.identity.application;

import fr.unify.identity.domain.UserAccount;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

final class FakeUserAccountRepository implements UserAccountRepository {

  private final Map<UUID, UserAccount> accounts = new LinkedHashMap<>();
  private int saveCount;
  private int deleteCount;
  private boolean rejectInvitationTransition;

  void add(UserAccount account) {
    accounts.values().removeIf(existing -> existing.personId().equals(account.personId()));
    accounts.put(account.id(), account);
  }

  void rejectInvitationTransition() {
    rejectInvitationTransition = true;
  }

  int saveCount() {
    return saveCount;
  }

  int deleteCount() {
    return deleteCount;
  }

  @Override
  public UserAccount save(UserAccount account) {
    saveCount++;
    accounts.put(account.id(), account);
    return account;
  }

  @Override
  public void delete(UserAccount account) {
    deleteCount++;
    accounts.remove(account.id());
  }

  @Override
  public Optional<UserAccount> findBySubject(String subject) {
    return accounts.values().stream()
        .filter(account -> account.subject().equals(subject))
        .findFirst();
  }

  @Override
  public Optional<UserAccount> findByPersonId(UUID personId) {
    return accounts.values().stream()
        .filter(account -> account.personId().equals(personId))
        .findFirst();
  }

  @Override
  public List<UserAccount> findByPersonIds(Collection<UUID> personIds) {
    return accounts.values().stream()
        .filter(account -> personIds.contains(account.personId()))
        .toList();
  }

  @Override
  public boolean markInvitationAccepted(UUID accountId) {
    UserAccount account = accounts.get(accountId);
    if (rejectInvitationTransition || account == null || !account.isInvitationPending()) {
      return false;
    }
    saveCount++;
    accounts.put(accountId, account.acceptInvitation());
    return true;
  }

  @Override
  public boolean existsByPersonId(UUID personId) {
    return accounts.values().stream().anyMatch(account -> account.personId().equals(personId));
  }

  @Override
  public Optional<UserAccount> findAnyByProfile(String profile) {
    return accounts.values().stream().filter(account -> account.hasProfile(profile)).findFirst();
  }

  @Override
  public List<UserAccount> findAllByProfile(String profile) {
    return accounts.values().stream().filter(account -> account.hasProfile(profile)).toList();
  }

  @Override
  public Map<String, Long> countAccountsByProfile() {
    Map<String, Long> counts = new LinkedHashMap<>();
    for (UserAccount account : accounts.values()) {
      for (String profile : account.profiles()) {
        counts.merge(profile, 1L, Long::sum);
      }
    }
    return counts;
  }
}
