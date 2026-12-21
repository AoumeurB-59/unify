package fr.unify.person.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.person.domain.PersonValidationException;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CreatePersonUseCaseTest {

  private final FakePersonRepository repository = new FakePersonRepository();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final AuthorizationPort authorization = requiredPermissions::add;
  private final CreatePersonUseCase useCase = new CreatePersonUseCase(repository, authorization);

  @Test
  void requiresCreatePermissionBeforeCreatingPerson() {
    useCase.create(
        new NewPerson(
            "Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie.dupont@example.test", null));

    assertThat(requiredPermissions).containsExactly(PersonPermissions.CREATE);
  }

  @Test
  void refusesCreationWhenPermissionIsDenied() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    CreatePersonUseCase denied = new CreatePersonUseCase(repository, denying);

    assertThatThrownBy(() ->
            denied.create(
                new NewPerson(
                    "Dupont",
                    "Marie",
                    LocalDate.of(1990, 5, 12),
                    "marie.dupont@example.test",
                    null)))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(repository.checkedEmails()).isEmpty();
  }

  @Test
  void normalizesEmailBeforeCheckingUniquenessAndSaving() {
    Person person =
        useCase.create(
            new NewPerson(
                "Dupont",
                "Marie",
                LocalDate.of(1990, 5, 12),
                "  Marie.Dupont@Example.TEST ",
                null));

    assertThat(person.email()).isEqualTo("marie.dupont@example.test");
    assertThat(repository.checkedEmails()).containsExactly("marie.dupont@example.test");
    assertThat(repository.savedEmails()).containsExactly("marie.dupont@example.test");
  }

  @Test
  void rejectsDuplicateEmail() {
    repository.addExistingEmail("marie.dupont@example.test");

    assertThatThrownBy(() ->
            useCase.create(
                new NewPerson(
                    "Dupont",
                    "Marie",
                    LocalDate.of(1990, 5, 12),
                    "MARIE.DUPONT@example.test",
                    null)))
        .isInstanceOf(DuplicatePersonEmailException.class);
    assertThat(repository.savedEmails()).isEmpty();
  }

  @Test
  void propagatesDomainValidationErrors() {
    assertThatThrownBy(() ->
            useCase.create(
                new NewPerson(" ", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null)))
        .isInstanceOf(PersonValidationException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(repository.checkedEmails()).isEmpty();
  }
}
