package fr.unify.person.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import fr.unify.person.domain.PersonFieldError;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.person.domain.PersonValidationException;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListPersonsUseCaseTest {

  private final FakePersonRepository repository = new FakePersonRepository();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final AuthorizationPort authorization = requiredPermissions::add;
  private final ListPersonsUseCase useCase = new ListPersonsUseCase(repository, authorization);

  @Test
  void requiresReadPermissionBeforeQueryingRepository() {
    useCase.list(2, 50, "  dupont ");

    assertThat(requiredPermissions).containsExactly(PersonPermissions.READ);
    assertThat(repository.lastListQuery())
        .isEqualTo(new FakePersonRepository.ListQuery(2, 50, "dupont"));
  }

  @Test
  void refusesWhenPermissionIsDenied() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    ListPersonsUseCase denied = new ListPersonsUseCase(repository, denying);

    assertThatThrownBy(() -> denied.list(0, 20, null)).isInstanceOf(AccessDeniedException.class);
    assertThat(repository.lastListQuery()).isNull();
  }

  @Test
  void treatsBlankSearchAsAbsent() {
    useCase.list(0, 20, "   ");

    assertThat(repository.lastListQuery().search()).isNull();
  }

  @Test
  void returnsRepositoryPage() {
    PageResult<fr.unify.person.domain.Person> expected =
        new PageResult<>(java.util.List.of(), 1, 20, 21, 2);
    repository.listResult(expected);

    assertThat(useCase.list(1, 20, null)).isSameAs(expected);
  }

  @Test
  void rejectsInvalidPagination() {
    assertThatThrownBy(() -> useCase.list(-1, 0, null))
        .isInstanceOfSatisfying(
            PersonValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .extracting(PersonFieldError::field, PersonFieldError::code)
                    .containsExactly(
                        tuple("page", PersonFieldError.OUT_OF_RANGE),
                        tuple("size", PersonFieldError.OUT_OF_RANGE)));

    assertThatThrownBy(() -> useCase.list(0, ListPersonsUseCase.MAX_PAGE_SIZE + 1, null))
        .isInstanceOfSatisfying(
            PersonValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .extracting(PersonFieldError::field, PersonFieldError::code)
                    .containsExactly(tuple("size", PersonFieldError.OUT_OF_RANGE)));
  }
}
