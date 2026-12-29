package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.UserAccount;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Adaptateur JPA du port de persistance des Comptes utilisateur. */
@Repository
public class JpaUserAccountRepositoryAdapter implements UserAccountRepository {

  private final SpringDataUserAccountRepository repository;

  public JpaUserAccountRepositoryAdapter(SpringDataUserAccountRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  @Override
  public UserAccount save(UserAccount account) {
    return repository.saveAndFlush(UserAccountEntity.from(account)).toDomain();
  }

  @Override
  public void delete(UserAccount account) {
    repository.deleteById(account.id());
    repository.flush();
  }

  @Override
  public Optional<UserAccount> findBySubject(String subject) {
    return repository.findBySubject(subject).map(UserAccountEntity::toDomain);
  }

  @Override
  public Optional<UserAccount> findByPersonId(UUID personId) {
    return repository.findByPersonId(personId).map(UserAccountEntity::toDomain);
  }

  @Override
  public List<UserAccount> findByPersonIds(Collection<UUID> personIds) {
    if (personIds.isEmpty()) {
      return List.of();
    }
    return repository.findByPersonIdIn(personIds).stream()
        .map(UserAccountEntity::toDomain)
        .toList();
  }

  @Override
  public boolean markInvitationAccepted(UUID accountId) {
    return repository.markInvitationAccepted(
            accountId, InvitationStatus.ACCEPTED, InvitationStatus.PENDING)
        == 1;
  }

  @Override
  public boolean existsByPersonId(UUID personId) {
    return repository.existsByPersonId(personId);
  }

  @Override
  public Optional<UserAccount> findAnyByProfile(String profile) {
    return repository.findFirstByProfilesContaining(profile).map(UserAccountEntity::toDomain);
  }

  @Override
  public List<UserAccount> findAllByProfile(String profile) {
    return repository.findAllByProfilesContaining(profile).stream()
        .map(UserAccountEntity::toDomain)
        .toList();
  }

  @Override
  public Map<String, Long> countAccountsByProfile() {
    List<Object[]> rows = repository.countAccountsByProfile();
    if (rows == null || rows.isEmpty()) {
      return Map.of();
    }
    Map<String, Long> counts = new HashMap<>();
    for (Object[] row : rows) {
      if (row != null && row.length >= 2 && row[0] != null && row[1] instanceof Number count) {
        counts.put(row[0].toString(), count.longValue());
      }
    }
    return Map.copyOf(counts);
  }
}
