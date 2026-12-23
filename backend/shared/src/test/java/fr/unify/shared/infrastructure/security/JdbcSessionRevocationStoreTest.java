package fr.unify.shared.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class JdbcSessionRevocationStoreTest {

  @Container
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  private static JdbcTemplate jdbcTemplate;
  private JdbcSessionRevocationStore store;

  @BeforeAll
  static void createSchema() throws SQLException {
    try (Connection connection =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Statement statement = connection.createStatement()) {
      statement.execute(
          """
          create table session_revocations (
            subject varchar(255) primary key,
            revoked_at timestamptz not null
          )
          """);
    }
    jdbcTemplate =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }

  @BeforeEach
  void setUp() {
    jdbcTemplate.update("delete from session_revocations");
    store = new JdbcSessionRevocationStore(jdbcTemplate);
  }

  @Test
  void returnsEmptyWhenSubjectWasNeverRevoked() {
    assertThat(store.revokedAt("subject-inconnu")).isEmpty();
  }

  @Test
  void recordsRevocationInstantForSubject() {
    Instant before = Instant.now().minusSeconds(1);
    store.revoke("subject-alice");

    Instant revokedAt = store.revokedAt("subject-alice").orElseThrow();
    assertThat(revokedAt).isAfter(before).isBefore(Instant.now().plusSeconds(1));
    assertThat(store.revokedAt("subject-bob")).isEmpty();
  }

  @Test
  void updatesInstantOnSubsequentRevocation() {
    jdbcTemplate.update(
        "insert into session_revocations (subject, revoked_at)"
            + " values ('subject-alice', '2020-01-01T00:00:00Z')");

    store.revoke("subject-alice");
    store.revoke("subject-alice");

    assertThat(
            jdbcTemplate.queryForObject("select count(*) from session_revocations", Integer.class))
        .isEqualTo(1);
    assertThat(store.revokedAt("subject-alice").orElseThrow())
        .isAfter(Instant.parse("2025-01-01T00:00:00Z"));
  }
}
