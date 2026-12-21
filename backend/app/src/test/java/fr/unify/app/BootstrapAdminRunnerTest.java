package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import fr.unify.identity.application.BootstrapAdministratorCommand;
import fr.unify.identity.application.BootstrapAdministratorResult;
import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import fr.unify.identity.application.BootstrapStatus;
import fr.unify.identity.application.InvalidPersonDraftException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;

class BootstrapAdminRunnerTest {

  private final BootstrapFirstAdministratorUseCase useCase =
      mock(BootstrapFirstAdministratorUseCase.class);
  private final ApplicationArguments arguments = mock(ApplicationArguments.class);
  private final Logger logger = (Logger) LoggerFactory.getLogger(BootstrapAdminRunner.class);
  private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

  @BeforeEach
  void attachLogs() {
    logs.start();
    logger.addAppender(logs);
  }

  @AfterEach
  void detachLogs() {
    logger.detachAppender(logs);
    logs.stop();
  }

  @Test
  void mapsPropertiesToCommandAndLogsCreatedState() {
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
    assertThat(logs.list)
        .anySatisfy(event ->
            assertThat(event.getFormattedMessage())
                .contains("Premier Administrateur créé")
                .contains("subject-admin"));
  }

  @Test
  void logsExistingAdministratorStateWithoutCreatingDuplicates() {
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

    assertThat(logs.list)
        .anySatisfy(event ->
            assertThat(event.getFormattedMessage())
                .contains("Un Administrateur existe déjà")
                .contains("subject-existing"));
  }

  @Test
  void convertsBlankOptionalValuesToNull() {
    when(useCase.bootstrap(any()))
        .thenReturn(
            new BootstrapAdministratorResult(
                BootstrapStatus.CREATED, UUID.randomUUID(), UUID.randomUUID(), "subject-admin"));
    BootstrapAdminProperties properties =
        new BootstrapAdminProperties("admin@example.test", " ", "", "  ", "  ");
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
            new InvalidPersonDraftException(
                List.of(new InvalidPersonDraftException.Violation("email", "REQUIRED"))));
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
        email, " Admin ", " Premier ", birthDate, " +33 6 00 00 00 00 ");
  }
}
