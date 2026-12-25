package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.PermissionMatrixChange;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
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

class ListPermissionMatrixChangesUseCaseTest {

  private static final Permission PERSON_READ =
      new Permission("person", "person", PermissionAction.READ);
  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000831");
  private static final String ADMIN_SUBJECT = "subject-admin";
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);

  private final FakePermissionMatrixChangeRepository repository =
      new FakePermissionMatrixChangeRepository();
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final Map<UUID, PersonSummary> persons = new HashMap<>();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private boolean authorized = true;
  private final ListPermissionMatrixChangesUseCase useCase =
      new ListPermissionMatrixChangesUseCase(
          repository,
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new AccessDeniedException("refus");
            }
          },
          accounts,
          personId -> Optional.ofNullable(persons.get(personId)));

  @Test
  void requiresPermissionMatrixReadPermissionBeforeQuerying() {
    authorized = false;

    assertThatThrownBy(() -> useCase.list(0, 20)).isInstanceOf(AccessDeniedException.class);
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.PERMISSION_MATRIX_READ);
    assertThat(repository.lastPage()).isEqualTo(-1);
  }

  @Test
  void rejectsInvalidPagination() {
    assertThatThrownBy(() -> useCase.list(-1, 101))
        .isInstanceOf(PermissionMatrixValidationException.class)
        .satisfies(exception -> {
          PermissionMatrixValidationException validation =
              (PermissionMatrixValidationException) exception;
          assertThat(validation.errors())
              .containsExactlyInAnyOrder(
                  new PermissionMatrixFieldError("page", PermissionMatrixFieldError.OUT_OF_RANGE),
                  new PermissionMatrixFieldError("size", PermissionMatrixFieldError.OUT_OF_RANGE));
        });
    assertThatThrownBy(() -> useCase.list(0, 0))
        .isInstanceOf(PermissionMatrixValidationException.class)
        .satisfies(exception ->
            assertThat(((PermissionMatrixValidationException) exception).errors())
                .containsExactly(
                    new PermissionMatrixFieldError(
                        "size", PermissionMatrixFieldError.OUT_OF_RANGE)));
    assertThat(repository.lastPage()).isEqualTo(-1);
  }

  @Test
  void returnsHistoryWithActorNamesResolvedFromAccountAndPerson() {
    accounts.add(UserAccount.create(PERSON_ID, ADMIN_SUBJECT, Set.of(Profile.ADMINISTRATEUR)));
    persons.put(
        PERSON_ID,
        new PersonSummary(PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test"));
    PermissionMatrixChange change =
        PermissionMatrixChange.create(
            UUID.randomUUID(),
            Instant.parse("2026-12-21T10:00:00Z"),
            ADMIN_SUBJECT,
            "psn-1",
            Profile.INTERVENANT,
            PERSON_READ,
            false,
            true);
    PermissionMatrixChangePage page = new PermissionMatrixChangePage(List.of(change), 0, 20, 1, 1);
    repository.returnSearchResult(page);

    PermissionMatrixChangeViewPage result = useCase.list(0, 20);

    assertThat(result.page()).isZero();
    assertThat(result.size()).isEqualTo(20);
    assertThat(result.totalElements()).isEqualTo(1);
    assertThat(result.totalPages()).isEqualTo(1);
    assertThat(result.items())
        .singleElement()
        .isEqualTo(new PermissionMatrixChangeView(change, "Marie", "Dupont"));
  }

  @Test
  void leavesActorNamesEmptyWhenAuthorAccountNoLongerExists() {
    PermissionMatrixChange change =
        PermissionMatrixChange.create(
            UUID.randomUUID(),
            Instant.parse("2026-12-21T10:00:00Z"),
            "subject-deleted",
            "psn-1",
            Profile.INTERVENANT,
            PERSON_READ,
            false,
            true);
    repository.returnSearchResult(new PermissionMatrixChangePage(List.of(change), 0, 20, 1, 1));

    PermissionMatrixChangeViewPage result = useCase.list(0, 20);

    assertThat(result.items())
        .singleElement()
        .isEqualTo(new PermissionMatrixChangeView(change, null, null));
  }
}
