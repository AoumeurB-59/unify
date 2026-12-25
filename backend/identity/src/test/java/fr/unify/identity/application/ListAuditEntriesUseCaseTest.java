package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ListAuditEntriesUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000300");
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);
  private static final String ADMIN_SUBJECT = "subject-admin";
  private final FakeAuditLogRepository repository = new FakeAuditLogRepository();
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final Map<UUID, PersonSummary> persons = new HashMap<>();
  private final Map<String, PersonSummary> personsByPseudonym = new HashMap<>();
  private final List<PersonSummary> searchMatches = new ArrayList<>();
  private String lastSearchQuery;
  private final PersonSearchPort personSearch =
      query -> {
        lastSearchQuery = query;
        return searchMatches;
      };
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private boolean authorized = true;
  private final ListAuditEntriesUseCase useCase =
      new ListAuditEntriesUseCase(
          repository,
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new AccessDeniedException("refus");
            }
          },
          personId -> "psn-" + personId,
          accounts,
          personId -> Optional.ofNullable(persons.get(personId)),
          pseudonyms -> personsByPseudonym,
          personSearch);

  @Test
  void requiresAuditReadPermissionBeforeQuerying() {
    authorized = false;

    assertThatThrownBy(() -> useCase.list(0, 20, null, null, null, null, null))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.AUDIT_READ);
    assertThat(repository.lastQuery()).isNull();
  }

  @Test
  void translatesFiltersAndPseudonymizesPersonForQuery() {
    Instant from = Instant.parse("2026-12-21T00:00:00Z");
    Instant to = Instant.parse("2026-12-22T00:00:00Z");

    useCase.list(1, 50, from, to, AuditEventType.ACCESS_DENIED, PERSON_ID, null);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.AUDIT_READ);
    assertThat(repository.lastQuery())
        .isEqualTo(
            new AuditLogQuery(1, 50, from, to, AuditEventType.ACCESS_DENIED, "psn-" + PERSON_ID));
  }

  @Test
  void rejectsInvalidPaginationAndInvertedPeriod() {
    assertThatThrownBy(() -> useCase.list(-1, 101, null, null, null, null, null))
        .isInstanceOf(AuditValidationException.class)
        .satisfies(exception -> {
          AuditValidationException validation = (AuditValidationException) exception;
          assertThat(validation.errors())
              .containsExactlyInAnyOrder(
                  new AuditFieldError("page", AuditFieldError.OUT_OF_RANGE),
                  new AuditFieldError("size", AuditFieldError.OUT_OF_RANGE));
        });
    assertThatThrownBy(() -> useCase.list(0, 0, null, null, null, null, null))
        .isInstanceOf(AuditValidationException.class)
        .satisfies(exception ->
            assertThat(((AuditValidationException) exception).errors())
                .containsExactly(new AuditFieldError("size", AuditFieldError.OUT_OF_RANGE)));
    assertThatThrownBy(() ->
            useCase.list(
                0,
                20,
                Instant.parse("2026-12-22T00:00:00Z"),
                Instant.parse("2026-12-21T00:00:00Z"),
                null,
                null,
                null))
        .isInstanceOf(AuditValidationException.class)
        .satisfies(exception ->
            assertThat(((AuditValidationException) exception).errors())
                .containsExactly(new AuditFieldError("period", AuditFieldError.INVALID_PERIOD)));
    assertThat(repository.lastQuery()).isNull();
  }

  @Test
  void acceptsInclusiveFromAndNullFilters() {
    useCase.list(0, 20, null, null, null, null, null);

    assertThat(repository.lastQuery()).isEqualTo(new AuditLogQuery(0, 20, null, null, null, null));
  }

  @Test
  void returnsPageWithActorAndTargetNamesResolvedFromAccountAndPerson() {
    UUID targetId = UUID.fromString("00000000-0000-0000-0000-000000000301");
    accounts.add(UserAccount.create(PERSON_ID, ADMIN_SUBJECT, Set.of(Profile.ADMINISTRATEUR)));
    persons.put(
        PERSON_ID,
        new PersonSummary(PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test"));
    personsByPseudonym.put(
        "psn-cible",
        new PersonSummary(
            targetId, "Martin", "Paul", LocalDate.of(1995, 1, 2), "paul.martin@example.test"));
    AuditEntry entry =
        AuditEntry.create(
            UUID.randomUUID(),
            Instant.parse("2026-12-21T10:00:00Z"),
            ADMIN_SUBJECT,
            AuditEventType.ACCESS_DENIED,
            "psn-cible",
            "corr",
            Map.of(),
            null);
    FakeAuditLogRepository returning =
        new FakeAuditLogRepository(new AuditPageResult(List.of(entry), 0, 20, 1, 1));
    ListAuditEntriesUseCase returningUseCase =
        new ListAuditEntriesUseCase(
            returning,
            permission -> {},
            personId -> "psn",
            accounts,
            personId -> Optional.ofNullable(persons.get(personId)),
            pseudonyms -> personsByPseudonym,
            personSearch);

    AuditEntryViewPage result = returningUseCase.list(0, 20, null, null, null, null, null);

    assertThat(result.page()).isZero();
    assertThat(result.size()).isEqualTo(20);
    assertThat(result.totalElements()).isEqualTo(1);
    assertThat(result.totalPages()).isEqualTo(1);
    assertThat(result.items())
        .singleElement()
        .isEqualTo(new AuditEntryView(entry, "Marie", "Dupont", "Paul", "Martin"));
  }

  @Test
  void leavesNamesEmptyForSystemActorAndUnresolvedTarget() {
    AuditEntry entry =
        AuditEntry.create(
            UUID.randomUUID(),
            Instant.parse("2026-12-21T10:00:00Z"),
            "system",
            AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED,
            "psn-inconnu",
            "corr",
            Map.of(),
            null);
    FakeAuditLogRepository returning =
        new FakeAuditLogRepository(new AuditPageResult(List.of(entry), 0, 20, 1, 1));
    ListAuditEntriesUseCase returningUseCase =
        new ListAuditEntriesUseCase(
            returning,
            permission -> {},
            personId -> "psn",
            accounts,
            personId -> Optional.ofNullable(persons.get(personId)),
            pseudonyms -> personsByPseudonym,
            personSearch);

    assertThat(returningUseCase.list(0, 20, null, null, null, null, null).items())
        .singleElement()
        .isEqualTo(new AuditEntryView(entry, null, null, null, null));
  }

  @Test
  void resolvesSearchTermToActorSubjectsAndTargetPseudonyms() {
    accounts.add(UserAccount.create(PERSON_ID, ADMIN_SUBJECT, Set.of(Profile.ADMINISTRATEUR)));
    searchMatches.add(
        new PersonSummary(PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test"));

    useCase.list(0, 20, null, null, null, null, "  Marie ");

    assertThat(lastSearchQuery).isEqualTo("Marie");
    assertThat(repository.lastQuery())
        .isEqualTo(
            new AuditLogQuery(
                0,
                20,
                null,
                null,
                null,
                null,
                new AuditPersonSearch(Set.of(ADMIN_SUBJECT), Set.of("psn-" + PERSON_ID))));
  }

  @Test
  void returnsNoResultsWhenSearchMatchesNoPerson() {
    useCase.list(0, 20, null, null, null, null, "inconnu");

    assertThat(lastSearchQuery).isEqualTo("inconnu");
    assertThat(repository.lastQuery())
        .isEqualTo(
            new AuditLogQuery(
                0, 20, null, null, null, null, new AuditPersonSearch(Set.of(), Set.of())));
  }

  @Test
  void treatsBlankSearchAsNoFilter() {
    useCase.list(0, 20, null, null, null, null, "   ");

    assertThat(lastSearchQuery).isNull();
    assertThat(repository.lastQuery()).isEqualTo(new AuditLogQuery(0, 20, null, null, null, null));
  }
}
