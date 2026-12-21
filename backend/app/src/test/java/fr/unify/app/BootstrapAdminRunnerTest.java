package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import fr.unify.identity.application.BootstrapAdministratorCommand;
import fr.unify.identity.application.BootstrapAdministratorResult;
import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import fr.unify.identity.application.BootstrapStatus;
import fr.unify.person.domain.PersonFieldError;
import fr.unify.person.domain.PersonValidationException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.ApplicationArguments;

class BootstrapAdminRunnerTest {

  private final BootstrapFirstAdministratorUseCase useCase =
      mock(BootstrapFirstAdministratorUseCase.class);
  private final ApplicationArguments arguments = mock(ApplicationArguments.class);

  @Test
  void mapsPropertiesToCommandAndReportsCreatedState() {
    when(useCase.bootstrap(any()))
        .thenReturn(
            new BootstrapAdministratorResult(
                BootstrapStatus.CREATED,
                UUID.fromString("00000000-0000-0000-0000-000000000100"),
                UUID.fromString("00000000-0000-0000-0000-000000000101"),
                "subject-admin"));
    BootstrapAdminRunner runner =
        new BootstrapAdminRunner(properties(" admin.premier@example.test ", "1980-01-01"), useCase);

    assertThatCode(() -> runner.run(arguments)).doesNotThrowAnyException();

    ArgumentCaptor<BootstrapAdministratorCommand> captor =
        ArgumentCaptor.forClass(BootstrapAdministratorCommand.class);
    verify(useCase).bootstrap(captor.capture());
    assertThat(captor.getValue())
        .isEqualTo(
            new BootstrapAdministratorCommand(
                "Admin",
                "Premier",
                LocalDate.of(1980, 1, 1),
                "admin.premier@example.test",
                "+33 6 00 00 00 00"));
  }

  @Test
  void reportsExistingAdminStateWithoutError() {
    when(useCase.bootstrap(any()))
        .thenReturn(
            new BootstrapAdministratorResult(
                BootstrapStatus.ALREADY_INITIALIZED,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "subject-existing"));
    BootstrapAdminRunner runner =
        new BootstrapAdminRunner(properties("admin.premier@example.test", "1980-01-01"), useCase);

    assertThatCode(() -> runner.run(arguments)).doesNotThrowAnyException();
  }

  @Test
  void convertsBlankOptionalValuesToNull() {
    when(useCase.bootstrap(any()))
        .thenReturn(
            new BootstrapAdministratorResult(
                BootstrapStatus.CREATED, UUID.randomUUID(), UUID.randomUUID(), "subject-admin"));
    BootstrapAdminProperties properties =
        new BootstrapAdminProperties(true, "admin@example.test", " ", "", "  ", "  ");
    BootstrapAdminRunner runner = new BootstrapAdminRunner(properties, useCase);

    runner.run(arguments);

    ArgumentCaptor<BootstrapAdministratorCommand> captor =
        ArgumentCaptor.forClass(BootstrapAdministratorCommand.class);
    verify(useCase).bootstrap(captor.capture());
    assertThat(captor.getValue().lastName()).isNull();
    assertThat(captor.getValue().firstName()).isNull();
    assertThat(captor.getValue().birthDate()).isNull();
    assertThat(captor.getValue().email()).isEqualTo("admin@example.test");
    assertThat(captor.getValue().phone()).isNull();
  }

  @Test
  void reportsPersonValidationErrorsExplicitly() {
    when(useCase.bootstrap(any()))
        .thenThrow(
            new PersonValidationException(List.of(new PersonFieldError("email", "REQUIRED"))));
    BootstrapAdminRunner runner = new BootstrapAdminRunner(properties(null, "1980-01-01"), useCase);

    assertThatThrownBy(() -> runner.run(arguments))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("email=REQUIRED");
  }

  @Test
  void rejectsMalformedBirthDateBeforeCallingUseCase() {
    BootstrapAdminRunner runner =
        new BootstrapAdminRunner(properties("admin@example.test", "12/05/1990"), useCase);

    assertThatThrownBy(() -> runner.run(arguments))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Date de naissance invalide");
    verifyNoInteractions(useCase);
  }

  private static BootstrapAdminProperties properties(String email, String birthDate) {
    return new BootstrapAdminProperties(
        true, email, " Admin ", " Premier ", birthDate, " +33 6 00 00 00 00 ");
  }
}
