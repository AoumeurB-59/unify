package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.PermissionMatrixChange;
import fr.unify.identity.domain.Profile;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ListPermissionMatrixChangesUseCaseTest {

  private static final Permission PERSON_READ =
      new Permission("person", "person", PermissionAction.READ);

  private final FakePermissionMatrixChangeRepository repository =
      new FakePermissionMatrixChangeRepository();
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
          });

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
  void returnsRepositoryPageUnchanged() {
    PermissionMatrixChange change =
        PermissionMatrixChange.create(
            UUID.randomUUID(),
            Instant.parse("2026-12-21T10:00:00Z"),
            "subject-admin",
            "psn-1",
            Profile.INTERVENANT,
            PERSON_READ,
            false,
            true);
    PermissionMatrixChangePage page = new PermissionMatrixChangePage(List.of(change), 0, 20, 1, 1);
    repository.returnSearchResult(page);

    assertThat(useCase.list(0, 20)).isEqualTo(page);
    assertThat(repository.lastPage()).isZero();
    assertThat(repository.lastSize()).isEqualTo(20);
  }
}
