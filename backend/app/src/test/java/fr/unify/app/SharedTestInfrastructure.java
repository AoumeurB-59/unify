package fr.unify.app;

import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Objects;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Infrastructure d'intégration mutualisée par exécution Surefire : une seule instance PostgreSQL
 * (et rôle applicatif), un seul serveur d'identité de test, un seul collecteur OTLP et un seul stub
 * d'API Admin Keycloak. Les contextes Spring dont la configuration concorde sont réutilisés ;
 * chaque classe réinitialise les données métier avant ses tests pour préserver l'isolation.
 */
final class SharedTestInfrastructure {

  static final String APP_USER = "unify_app";
  static final String APP_PASSWORD = "unify-app-test-password";
  static final String PSEUDONYM_KEY = "change-me-local-dev";
  static final String AUTH_EVENTS_SECRET = "auth-events-test-secret";
  static final String KEYCLOAK_CLIENT_SECRET = "backend-secret";

  static final PostgreSQLContainer<?> POSTGRES;
  static final TestIdentityServer IDENTITY;
  static final OtlpCaptureServer OTLP;
  static final KeycloakAdminStub KEYCLOAK;
  private static final JdbcTemplate OWNER_JDBC;
  private static final List<String[]> SEED_PERMISSIONS =
      List.of(
          new String[] {"identity", "account", "READ"},
          new String[] {"identity", "account", "CREATE"},
          new String[] {"identity", "account", "UPDATE"},
          new String[] {"identity", "account", "DELETE"},
          new String[] {"identity", "profile", "READ"},
          new String[] {"identity", "profile", "CREATE"},
          new String[] {"identity", "profile", "UPDATE"},
          new String[] {"identity", "profile", "DELETE"},
          new String[] {"identity", "audit", "READ"},
          new String[] {"identity", "permission-matrix", "READ"},
          new String[] {"identity", "permission-matrix", "UPDATE"},
          new String[] {"identity", "design-system", "READ"},
          new String[] {"identity", "design-system", "UPDATE"},
          new String[] {"person", "person", "READ"},
          new String[] {"person", "person", "CREATE"},
          new String[] {"person", "person", "UPDATE"},
          new String[] {"person", "person", "DELETE"});

  static {
    POSTGRES =
        new PostgreSQLContainer<>("postgres:17-alpine")
            .withInitScript("db/test/01-create-app-role.sql");
    POSTGRES.start();
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .locations("classpath:db/migration")
        .load()
        .migrate();
    OWNER_JDBC =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    OWNER_JDBC.execute("GRANT SELECT ON TABLE flyway_schema_history TO " + APP_USER);
    IDENTITY = new TestIdentityServer();
    OTLP = new OtlpCaptureServer();
    KEYCLOAK = new KeycloakAdminStub();
    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> {
                  KEYCLOAK.close();
                  OTLP.close();
                  IDENTITY.close();
                  POSTGRES.stop();
                },
                "shared-test-infrastructure-shutdown"));
  }

  private SharedTestInfrastructure() {}

  /**
   * Enregistre les propriétés communes (base mutualisée en rôle applicatif + Flyway propriétaire,
   * identité de test, OTLP, stub Keycloak) et prépare un état propre au démarrage du contexte.
   * Appelée par les méthodes {@code @DynamicPropertySource} des classes d'intégration.
   */
  static void register(DynamicPropertyRegistry registry) {
    Objects.requireNonNull(registry, "registry");
    resetState();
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
    registry.add("unify.identity.keycloak.admin-url", KEYCLOAK::baseUrl);
    registry.add("unify.identity.keycloak.client-secret", () -> KEYCLOAK_CLIENT_SECRET);
    registry.add("unify.audit.pseudonym-key", () -> PSEUDONYM_KEY);
    registry.add("unify.auth-events.secret", () -> AUTH_EVENTS_SECRET);
  }

  /** Réinitialise les données métier et la matrice de permissions seedée avant chaque test. */
  static void resetState() {
    resetDatabase();
    KEYCLOAK.reset();
  }

  static void resetDatabase() {
    OWNER_JDBC.update("delete from design_system_fonts");
    OWNER_JDBC.update("delete from design_system_themes where built_in = false");
    OWNER_JDBC.update(
        "update design_system_themes set is_default = false where key <> 'papier-encre' and is_default");
    OWNER_JDBC.update(
        "update design_system_themes set is_default = true where key = 'papier-encre' and not is_default");
    OWNER_JDBC.execute(
        """
        truncate table
          user_account_profiles,
          user_accounts,
          email_change_requests,
          persons,
          audit_logs,
          permission_matrix_changes,
          profile_permissions,
          jobs,
          connection_history,
          technical_logs,
          session_revocations
        restart identity cascade
        """);
    OWNER_JDBC.update(
        """
        delete from profiles where code not in (
          'ADMINISTRATEUR',
          'PERSONNEL_ADMINISTRATIF',
          'INTERVENANT',
          'ELEVE_ADHERENT',
          'PARENT_RESPONSABLE_LEGAL'
        )
        """);
    for (String[] permission : SEED_PERMISSIONS) {
      OWNER_JDBC.update(
          "insert into profile_permissions (profile, module, feature, action) values (?, ?, ?, ?)",
          "ADMINISTRATEUR",
          permission[0],
          permission[1],
          permission[2]);
    }
  }

  static JdbcTemplate ownerJdbc() {
    return OWNER_JDBC;
  }

  static void executeAsOwner(String sql) {
    try (java.sql.Connection connection =
            java.sql.DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Statement statement = connection.createStatement()) {
      statement.execute(sql);
    } catch (SQLException exception) {
      throw new IllegalStateException(exception);
    }
  }
}
