package fr.unify.shared;

import org.testcontainers.containers.PostgreSQLContainer;

/** Instance PostgreSQL unique partagée par les tests JDBC du module shared (ADR 0038). */
public final class SharedPostgresTestSupport {

  public static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:17-alpine");

  static {
    POSTGRES.start();
    Runtime.getRuntime()
        .addShutdownHook(new Thread(POSTGRES::stop, "shared-module-postgres-shutdown"));
  }

  private SharedPostgresTestSupport() {}
}
