package fr.unify.worker;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/** Outils de base PostgreSQL des tests du worker : rôle applicatif et migrations Flyway réelles. */
final class TestDatabase {

  static final String APP_USER = "unify_app";
  static final String APP_PASSWORD = "unify-app-test-password";

  private TestDatabase() {}

  static void createAppRole(PostgreSQLContainer<?> container) throws SQLException {
    try (Connection connection =
            DriverManager.getConnection(
                container.getJdbcUrl(), container.getUsername(), container.getPassword());
        Statement statement = connection.createStatement()) {
      statement.execute(
          "CREATE ROLE " + APP_USER + " LOGIN PASSWORD '" + APP_PASSWORD + "' NOSUPERUSER");
    }
  }

  static void migrate(PostgreSQLContainer<?> container) {
    Flyway.configure()
        .dataSource(container.getJdbcUrl(), container.getUsername(), container.getPassword())
        .locations("filesystem:" + migrationsDirectory().toAbsolutePath())
        .load()
        .migrate();
  }

  static JdbcTemplate ownerJdbc(PostgreSQLContainer<?> container) {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            container.getJdbcUrl(), container.getUsername(), container.getPassword()));
  }

  static Path migrationsDirectory() {
    Path current = Path.of("").toAbsolutePath();
    while (current != null) {
      Path candidate = current.resolve("backend/app/src/main/resources/db/migration");
      if (Files.isDirectory(candidate)) {
        return candidate;
      }
      current = current.getParent();
    }
    throw new IllegalStateException(
        "Répertoire de migrations introuvable depuis " + Path.of("").toAbsolutePath());
  }
}
