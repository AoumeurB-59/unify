package fr.unify.identity.infrastructure.persistence;

import org.testcontainers.containers.PostgreSQLContainer;

/** Instance PostgreSQL unique partagée par les tests JDBC de persistance identité (ADR 0038). */
final class SharedIdentityPostgres {

  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  static {
    POSTGRES.start();
    Runtime.getRuntime()
        .addShutdownHook(new Thread(POSTGRES::stop, "identity-persistence-postgres-shutdown"));
  }

  private SharedIdentityPostgres() {}
}
