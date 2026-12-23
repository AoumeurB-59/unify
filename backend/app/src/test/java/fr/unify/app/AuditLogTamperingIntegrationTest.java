package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.AuditChainVerification;
import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.AuditLogRepository;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Vérifie sur une base dédiée qu'une tentative d'UPDATE/DELETE échoue avec le rôle applicatif et
 * qu'une altération provoquée hors droits applicatifs (propriétaire de la table) est détectée par
 * la vérification de la chaîne de hachage.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditLogTamperingIntegrationTest extends SharedIntegrationTest {

  private static final String APP_USER = "unify_app";
  private static final String APP_PASSWORD = "unify-app-test-password";
  private static final TestIdentityServer IDENTITY = SharedTestInfrastructure.IDENTITY;
  private static final OtlpCaptureServer OTLP = SharedTestInfrastructure.OTLP;

  private static final PostgreSQLContainer<?> POSTGRES = SharedTestInfrastructure.POSTGRES;

  @BeforeEach
  void resetState() {
    SharedTestInfrastructure.resetState();
  }

  @LocalServerPort private int port;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private AuditLogRecorder auditLogRecorder;
  @Autowired private AuditLogRepository auditLogRepository;
  @Autowired private VerifyAuditChainUseCase verifyAuditChainUseCase;

  @Test
  void rejectsUpdateAndDeleteWithApplicationRoleAndDetectsTampering() {
    AuditEntry first =
        auditLogRecorder.record(
            new AuditEvent(
                "system",
                AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED,
                UUID.randomUUID(),
                Map.of()));
    AuditEntry second =
        auditLogRecorder.record(
            new AuditEvent("subject", AuditEventType.ACCESS_DENIED, null, Map.of("reason", "X")));
    auditLogRecorder.record(
        new AuditEvent("subject", AuditEventType.ACCESS_DENIED, null, Map.of("reason", "Y")));

    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();

    assertThatThrownBy(() ->
            jdbcTemplate.update(
                "update audit_logs set actor = 'intrus' where sequence = ?", second.sequence()))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("permission denied");
    assertThatThrownBy(() ->
            jdbcTemplate.update("delete from audit_logs where sequence = ?", second.sequence()))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("permission denied");
    assertThat(verifyAuditChainUseCase.verify().valid()).isTrue();

    // Simule une altération hors application (superutilisateur / DBA) qui contourne les droits.
    tamperAsOwner(second.sequence());

    AuditChainVerification verification = verifyAuditChainUseCase.verify();
    assertThat(verification.valid()).isFalse();
    assertThat(verification.checkedEntries()).isEqualTo(1);
    assertThat(verification.brokenSequence()).isEqualTo(second.sequence());
    assertThat(verification.brokenEntryId()).isEqualTo(second.id());
    assertThat(verification.reason()).contains("entry_hash");

    AuditVerificationRunner runner =
        new AuditVerificationRunner(new VerifyAuditChainUseCase(auditLogRepository));
    assertThatThrownBy(() -> runner.run(null))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("séquence " + second.sequence())
        .hasMessageContaining(second.id().toString());
    assertThat(first.sequence()).isLessThan(second.sequence());
  }

  private static void tamperAsOwner(long sequence) {
    try (Connection connection =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        PreparedStatement statement =
            connection.prepareStatement(
                "update audit_logs set actor = 'intrus' where sequence = ?")) {
      statement.setLong(1, sequence);
      statement.executeUpdate();
    } catch (SQLException exception) {
      throw new IllegalStateException("Impossible d'altérer le journal pour le test", exception);
    }
  }
}
