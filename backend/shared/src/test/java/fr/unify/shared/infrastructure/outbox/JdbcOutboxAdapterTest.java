package fr.unify.shared.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.shared.application.DomainEvent;
import fr.unify.shared.application.PeriodicJobType;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class JdbcOutboxAdapterTest {

  @Container
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  private static JdbcTemplate jdbcTemplate;
  private static TransactionTemplate transactionTemplate;
  private JdbcOutboxAdapter adapter;

  @BeforeAll
  static void createSchema() throws SQLException {
    try (Connection connection =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Statement statement = connection.createStatement()) {
      statement.execute(
          """
          create table jobs (
            id uuid primary key default gen_random_uuid(),
            type varchar(100) not null,
            idempotency_key varchar(255) not null,
            payload jsonb not null default '{}'::jsonb,
            max_attempts integer not null default 5,
            constraint uq_jobs_type_idempotency_key unique (type, idempotency_key)
          )
          """);
    }
    DriverManagerDataSource dataSource =
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    jdbcTemplate = new JdbcTemplate(dataSource);
    transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
  }

  @BeforeEach
  void setUp() {
    jdbcTemplate.update("delete from jobs");
    adapter = new JdbcOutboxAdapter(jdbcTemplate, 7);
  }

  @Test
  void writesEventInCurrentTransactionAndCommitsWithIt() {
    transactionTemplate.executeWithoutResult(status ->
        adapter.publish(
            new DomainEvent(
                PeriodicJobType.PURGE_RETENTION.name(), "slot-1", Map.of("cutoff", "2026"))));

    Map<String, Object> row =
        jdbcTemplate.queryForMap(
            "select type, idempotency_key, payload::text, max_attempts from jobs");
    assertThat(row.get("type")).isEqualTo("PURGE_RETENTION");
    assertThat(row.get("idempotency_key")).isEqualTo("slot-1");
    assertThat(row.get("payload").toString()).contains("\"cutoff\"").contains("2026");
    assertThat(row.get("max_attempts")).isEqualTo(7);
  }

  @Test
  void rollsBackEventWhenTransactionRollsBack() {
    transactionTemplate.executeWithoutResult(status -> {
      adapter.publish(new DomainEvent("TYPE", "rolled-back", Map.of()));
      status.setRollbackOnly();
    });

    assertThat(countJobs()).isZero();
  }

  @Test
  void ignoresDuplicateEventWithSameTypeAndIdempotencyKey() {
    transactionTemplate.executeWithoutResult(status -> {
      adapter.publish(new DomainEvent("TYPE", "duplicate", Map.of("attempt", "1")));
      adapter.publish(new DomainEvent("TYPE", "duplicate", Map.of("attempt", "2")));
    });

    assertThat(countJobs()).isEqualTo(1);
    assertThat(jdbcTemplate.queryForObject("select payload::text from jobs", String.class))
        .contains("\"attempt\"");

    transactionTemplate.executeWithoutResult(
        status -> adapter.publish(new DomainEvent("OTHER", "duplicate", Map.of())));
    assertThat(countJobs()).isEqualTo(2);
  }

  @Test
  void refusesPublicationOutsideActiveTransaction() {
    assertThatThrownBy(() -> adapter.publish(new DomainEvent("TYPE", "no-tx", Map.of())))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("transaction");

    assertThat(countJobs()).isZero();
  }

  @Test
  void rejectsInvalidConfiguration() {
    assertThatThrownBy(() -> new JdbcOutboxAdapter(null, 5))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new JdbcOutboxAdapter(jdbcTemplate, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new JdbcOutboxAdapter(jdbcTemplate, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private long countJobs() {
    Long count = jdbcTemplate.queryForObject("select count(*) from jobs", Long.class);
    return count == null ? 0L : count;
  }
}
