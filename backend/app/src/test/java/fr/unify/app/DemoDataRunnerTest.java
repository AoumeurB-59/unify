package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import fr.unify.identity.application.DemoDataLoadResult;
import fr.unify.identity.application.LoadDemoDataUseCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

class DemoDataRunnerTest {

  private final LoadDemoDataUseCase useCase = mock(LoadDemoDataUseCase.class);
  private final ApplicationArguments arguments = mock(ApplicationArguments.class);
  private final Logger logger = (Logger) LoggerFactory.getLogger(DemoDataRunner.class);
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
  void loadsDemoAccountsOutsideCommandModeAndLogsCounts() {
    when(useCase.load(DemoAccounts.fakeAccounts())).thenReturn(new DemoDataLoadResult(5, 0));
    DemoDataRunner runner = new DemoDataRunner(useCase, new MockEnvironment());

    runner.run(arguments);

    verify(useCase).load(DemoAccounts.fakeAccounts());
    assertThat(logs.list)
        .anySatisfy(event ->
            assertThat(event.getFormattedMessage())
                .contains("5")
                .contains("0")
                .contains("démonstration"));
  }

  @Test
  void skipsLoadingInExplicitCommandMode() {
    DemoDataRunner runner =
        new DemoDataRunner(
            useCase,
            new MockEnvironment()
                .withProperty("unify.command-mode", "true")
                .withProperty("unify.bootstrap.enabled", "true"));

    runner.run(arguments);

    verifyNoInteractions(useCase);
    assertThat(logs.list)
        .anySatisfy(event -> assertThat(event.getFormattedMessage()).contains("commande"));
  }

  @Test
  void loadsDemoAccountsWhenBootstrapRunsAtServerStartup() {
    when(useCase.load(DemoAccounts.fakeAccounts())).thenReturn(new DemoDataLoadResult(5, 0));
    DemoDataRunner runner =
        new DemoDataRunner(
            useCase, new MockEnvironment().withProperty("unify.bootstrap.enabled", "true"));

    runner.run(arguments);

    verify(useCase).load(DemoAccounts.fakeAccounts());
  }

  @Test
  void skipsLoadingInAuditVerificationCommandMode() {
    DemoDataRunner runner =
        new DemoDataRunner(
            useCase, new MockEnvironment().withProperty("unify.audit.verify.enabled", "true"));

    runner.run(arguments);

    verifyNoInteractions(useCase);
  }
}
