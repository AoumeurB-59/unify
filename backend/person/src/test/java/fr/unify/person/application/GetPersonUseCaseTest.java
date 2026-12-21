package fr.unify.person.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetPersonUseCaseTest {

  private final FakePersonRepository repository = new FakePersonRepository();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final AuthorizationPort authorization = requiredPermissions::add;
  private final GetPersonUseCase useCase = new GetPersonUseCase(repository, authorization);

  @Test
  void returnsExistingPersonAfterCheckingReadPermission() {
    Person person =
        Person.create("Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null);
    repository.add(person);

    assertThat(useCase.get(person.id())).isSameAs(person);
    assertThat(requiredPermissions).containsExactly(PersonPermissions.READ);
  }

  @Test
  void refusesWhenPermissionIsDenied() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    GetPersonUseCase denied = new GetPersonUseCase(repository, denying);

    assertThatThrownBy(() -> denied.get(UUID.randomUUID()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void throwsWhenPersonDoesNotExist() {
    UUID id = UUID.fromString("00000000-0000-0000-0000-000000000404");

    assertThatThrownBy(() -> useCase.get(id))
        .isInstanceOf(PersonNotFoundException.class)
        .hasMessageContaining(id.toString());
  }
}
