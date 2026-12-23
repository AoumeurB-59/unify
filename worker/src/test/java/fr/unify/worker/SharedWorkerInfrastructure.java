package fr.unify.worker;

import java.sql.SQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Infrastructure mutualisée des tests du worker : une seule instance PostgreSQL migrée, rôle
 * applicatif créé, et un seul collecteur OTLP par exécution Surefire.
 */
final class SharedWorkerInfrastructure {

  static final OtlpCaptureServer OTLP = new OtlpCaptureServer();
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
  static final JdbcTemplate OWNER_JDBC;

  static {
    POSTGRES.start();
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
                  OTLP.close();
                  POSTGRES.stop();
                },
                "shared-worker-infrastructure-shutdown"));
  }

  private SharedWorkerInfrastructure() {}
}
