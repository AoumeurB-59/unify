package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Cas d'usage de consultation du journal d'audit, réservé au Profil détenteur de la permission
 * {@code identity/audit/READ} (Administrateur au lot 1), avec filtres par période, type d'événement
 * et Personne (pseudonymisée pour la recherche, ou recherche libre par nom, prénom ou identifiant
 * UUID d'un acteur ou d'une cible). Le nom de l'acteur et celui de la Personne cible sont résolus à
 * la lecture depuis les Comptes utilisateur et les Personnes, afin de respecter l'anonymisation
 * RGPD et de rester vides pour les acteurs sans Compte (system, anonymous, keycloak) ou supprimés.
 */
public final class ListAuditEntriesUseCase {

  public static final int MAX_PAGE_SIZE = 100;

  private final AuditLogRepository repository;
  private final AuthorizationPort authorization;
  private final PersonPseudonymizer pseudonymizer;
  private final UserAccountRepository accounts;
  private final PersonDirectoryPort personDirectory;
  private final PseudonymPersonDirectoryPort pseudonymPersonDirectory;
  private final PersonSearchPort personSearch;

  public ListAuditEntriesUseCase(
      AuditLogRepository repository,
      AuthorizationPort authorization,
      PersonPseudonymizer pseudonymizer,
      UserAccountRepository accounts,
      PersonDirectoryPort personDirectory,
      PseudonymPersonDirectoryPort pseudonymPersonDirectory,
      PersonSearchPort personSearch) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.pseudonymizer = Objects.requireNonNull(pseudonymizer, "pseudonymizer");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.personDirectory = Objects.requireNonNull(personDirectory, "personDirectory");
    this.pseudonymPersonDirectory =
        Objects.requireNonNull(pseudonymPersonDirectory, "pseudonymPersonDirectory");
    this.personSearch = Objects.requireNonNull(personSearch, "personSearch");
  }

  public AuditEntryViewPage list(
      int page,
      int size,
      Instant from,
      Instant to,
      AuditEventType eventType,
      UUID personId,
      String search) {
    authorization.require(IdentityPermissions.AUDIT_READ);
    List<AuditFieldError> errors = new ArrayList<>();
    if (page < 0) {
      errors.add(new AuditFieldError("page", AuditFieldError.OUT_OF_RANGE));
    }
    if (size < 1 || size > MAX_PAGE_SIZE) {
      errors.add(new AuditFieldError("size", AuditFieldError.OUT_OF_RANGE));
    }
    if (from != null && to != null && from.isAfter(to)) {
      errors.add(new AuditFieldError("period", AuditFieldError.INVALID_PERIOD));
    }
    if (!errors.isEmpty()) {
      throw new AuditValidationException(errors);
    }
    String personPseudonym = personId == null ? null : pseudonymizer.pseudonymize(personId);
    AuditPersonSearch personSearchFilter = resolvePersonSearch(search);
    AuditPageResult result =
        repository.search(
            new AuditLogQuery(
                page, size, from, to, eventType, personPseudonym, personSearchFilter));
    Map<String, Optional<PersonSummary>> actors = new HashMap<>();
    Set<String> targetPseudonyms =
        result.items().stream()
            .map(AuditEntry::personPseudonym)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Map<String, PersonSummary> targets =
        pseudonymPersonDirectory.findByPseudonyms(targetPseudonyms);
    List<AuditEntryView> items =
        result.items().stream()
            .map(entry -> {
              Optional<PersonSummary> actor =
                  actors.computeIfAbsent(entry.actor(), this::findActor);
              PersonSummary target =
                  entry.personPseudonym() == null ? null : targets.get(entry.personPseudonym());
              return viewOf(entry, actor, target);
            })
            .toList();
    return new AuditEntryViewPage(
        items, result.page(), result.size(), result.totalElements(), result.totalPages());
  }

  private AuditPersonSearch resolvePersonSearch(String search) {
    if (search == null || search.isBlank()) {
      return null;
    }
    List<UUID> matchedPersonIds =
        personSearch.search(search.trim()).stream().map(PersonSummary::id).distinct().toList();
    if (matchedPersonIds.isEmpty()) {
      return new AuditPersonSearch(Set.of(), Set.of());
    }
    Set<String> actorSubjects =
        accounts.findByPersonIds(matchedPersonIds).stream()
            .map(UserAccount::subject)
            .collect(Collectors.toUnmodifiableSet());
    Set<String> personPseudonyms =
        matchedPersonIds.stream()
            .map(pseudonymizer::pseudonymize)
            .collect(Collectors.toUnmodifiableSet());
    return new AuditPersonSearch(actorSubjects, personPseudonyms);
  }

  private Optional<PersonSummary> findActor(String subject) {
    return accounts
        .findBySubject(subject)
        .flatMap(account -> personDirectory.findById(account.personId()));
  }

  private static AuditEntryView viewOf(
      AuditEntry entry, Optional<PersonSummary> actor, PersonSummary target) {
    return new AuditEntryView(
        entry,
        actor.map(PersonSummary::firstName).orElse(null),
        actor.map(PersonSummary::lastName).orElse(null),
        target == null ? null : target.firstName(),
        target == null ? null : target.lastName());
  }
}
