package fr.unify.worker;

import java.sql.SQLException;
import java.time.Duration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * Infrastructure mutualisée des tests du worker : une seule instance PostgreSQL migrée, rôle
 * applicatif créé, un seul collecteur OTLP et un seul Mailpit capturant les e-mails techniques émis
 * par le worker (ADR 0038, ADR 0040).
 */
final class SharedWorkerInfrastructure {

  static final OtlpCaptureServer OTLP = new OtlpCaptureServer();
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
  static final GenericContainer<?> MAILPIT =
      new GenericContainer<>("axllent/mailpit:v1.35.1")
          .withExposedPorts(1025, 8025)
          .waitingFor(
              Wait.forHttp("/readyz").forPort(8025).withStartupTimeout(Duration.ofMinutes(2)));
  static final JdbcTemplate OWNER_JDBC;

  static {
    POSTGRES.start();
    MAILPIT.start();
    try {
      TestDatabase.createAppRole(POSTGRES);
    } catch (SQLException exception) {
      throw new IllegalStateException("Création du rôle applicatif impossible", exception);
    }
    TestDatabase.migrate(POSTGRES);
    OWNER_JDBC = TestDatabase.ownerJdbc(POSTGRES);
    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> {
                  MAILPIT.stop();
                  OTLP.close();
                  POSTGRES.stop();
                },
                "shared-worker-infrastructure-shutdown"));
  }

  private SharedWorkerInfrastructure() {}
}
