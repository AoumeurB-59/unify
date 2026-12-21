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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Vérifie sur une base dédiée qu'une tentative d'UPDATE/DELETE échoue avec le rôle applicatif et
 * qu'une altération provoquée hors droits applicatifs (propriétaire de la table) est détectée par
 * la vérification de la chaîne de hachage.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AuditLogTamperingIntegrationTest {

  private static final String APP_USER = "unify_app";
  private static final String APP_PASSWORD = "unify-app-test-password";
  private static final TestIdentityServer IDENTITY = new TestIdentityServer();
  private static final OtlpCaptureServer OTLP = new OtlpCaptureServer();

  @Container
  static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:17-alpine")
          .withInitScript("db/test/01-create-app-role.sql");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", () -> APP_USER);
    registry.add("spring.datasource.password", () -> APP_PASSWORD);
    registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
    registry.add("spring.flyway.user", POSTGRES::getUsername);
    registry.add("spring.flyway.password", POSTGRES::getPassword);
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", IDENTITY::issuer);
    registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", IDENTITY::jwkSetUri);
  }

  @AfterAll
  static void closeServers() {
    OTLP.close();
    IDENTITY.close();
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
