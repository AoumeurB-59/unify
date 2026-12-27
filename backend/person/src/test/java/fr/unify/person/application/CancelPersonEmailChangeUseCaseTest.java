package fr.unify.person.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.person.domain.Person;
import fr.unify.shared.application.AccessDeniedException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CancelPersonEmailChangeUseCaseTest {

  private static final UUID MISSING_ID = UUID.fromString("00000000-0000-0000-0000-000000000902");

  private final FakePersonRepository repository = new FakePersonRepository();
  private final FakePersonEmailAdministrationPort administration =
      new FakePersonEmailAdministrationPort();
  private final CancelPersonEmailChangeUseCase useCase =
      new CancelPersonEmailChangeUseCase(
          repository, permission -> {}, () -> Optional.of("subject-admin"), administration);

  @Test
  void cancelsWithAuthenticatedAdministratorActor() {
    Person person =
        Person.create("Dupont", "Marie", LocalDate.of(1990, 5, 12), "marie@example.test", null);
    repository.add(person);

    useCase.cancel(person.id());

    assertThat(administration.cancels())
        .containsExactly(
            new FakePersonEmailAdministrationPort.CancelCall(person.id(), "subject-admin"));
  }

  @Test
  void refusesUnknownPersonAndMissingPermission() {
    assertThatThrownBy(() -> useCase.cancel(MISSING_ID))
        .isInstanceOf(PersonNotFoundException.class);

    CancelPersonEmailChangeUseCase denied =
        new CancelPersonEmailChangeUseCase(
            repository,
            permission -> {
              throw new AccessDeniedException("Permission refusée");
            },
            () -> Optional.of("subject-admin"),
            administration);
    assertThatThrownBy(() -> denied.cancel(MISSING_ID)).isInstanceOf(AccessDeniedException.class);
    assertThat(administration.cancels()).isEmpty();
  }
}
