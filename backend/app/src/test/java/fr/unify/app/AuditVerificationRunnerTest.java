package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import fr.unify.identity.application.AuditChainVerification;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;

class AuditVerificationRunnerTest {

  private final VerifyAuditChainUseCase useCase = mock(VerifyAuditChainUseCase.class);
  private final ApplicationArguments arguments = mock(ApplicationArguments.class);
  private final Logger logger = (Logger) LoggerFactory.getLogger(AuditVerificationRunner.class);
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
  void logsValidChainWithCheckedCount() {
    when(useCase.verify()).thenReturn(AuditChainVerification.valid(7));
    AuditVerificationRunner runner = new AuditVerificationRunner(useCase);

    assertThatCode(() -> runner.run(arguments)).doesNotThrowAnyException();

    assertThat(logs.list)
        .anySatisfy(event ->
            assertThat(event.getFormattedMessage())
                .contains("Chaîne d'audit valide")
                .contains("7"));
  }

  @Test
  void logsTamperedEntryAndFailsWhenChainIsInvalid() {
    UUID entryId = UUID.fromString("00000000-0000-0000-0000-000000000900");
    when(useCase.verify())
        .thenReturn(
            new AuditChainVerification(false, 2, 3L, entryId, "entry_hash ne correspond pas"));
    AuditVerificationRunner runner = new AuditVerificationRunner(useCase);

    assertThatThrownBy(() -> runner.run(arguments))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("séquence 3")
        .hasMessageContaining(entryId.toString())
        .hasMessageContaining("entry_hash");

    assertThat(logs.list)
        .anySatisfy(event ->
            assertThat(event.getFormattedMessage())
                .contains("Chaîne d'audit invalide")
                .contains("séquence 3"));
  }
}
