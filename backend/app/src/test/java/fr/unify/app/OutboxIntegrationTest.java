package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import fr.unify.shared.application.DomainEvent;
import fr.unify.shared.application.DomainEventPublisher;
import fr.unify.shared.application.PeriodicJobType;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Vérifie l'atomicité métier + outbox sur PostgreSQL : l'événement de domaine est écrit dans la
 * même transaction que l'écriture métier, avec rollback commun et protection contre les doublons
 * (ADR 0019, ADR 0036).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OutboxIntegrationTest {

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
  @Autowired private PersonRepository personRepository;
  @Autowired private DomainEventPublisher domainEventPublisher;
  @Autowired private PlatformTransactionManager transactionManager;

  private TransactionTemplate transactions;

  @BeforeEach
  void setUp() {
    transactions = new TransactionTemplate(transactionManager);
    jdbcTemplate.update("delete from jobs");
    jdbcTemplate.update("delete from persons");
  }

  @Test
  void migratesOutboxJobAndRetentionTables() {
    Integer migrations =
        ownerJdbc()
            .queryForObject(
                "select count(*) from flyway_schema_history where version = '12' and success = true",
                Integer.class);
    Integer jobUniqueConstraint =
        jdbcTemplate.queryForObject(
            "select count(*) from pg_constraint where conname = 'uq_jobs_type_idempotency_key' and contype = 'u'",
            Integer.class);
    Boolean canUpdateJobs =
        jdbcTemplate.queryForObject(
            "select has_table_privilege(current_user, 'jobs', 'UPDATE')", Boolean.class);

    assertThat(migrations).isEqualTo(1);
    assertThat(jobUniqueConstraint).isEqualTo(1);
    assertThat(canUpdateJobs).isTrue();
    assertThat(
            jdbcTemplate.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public'",
                String.class))
        .contains("jobs", "connection_history", "technical_logs");
  }

  @Test
  void commitsBusinessWriteAndOutboxEventInSameTransaction() {
    Person person = person("alice@example.test");

    transactions.executeWithoutResult(status -> {
      personRepository.save(person);
      domainEventPublisher.publish(
          new DomainEvent(
              PeriodicJobType.PURGE_RETENTION.name(), "commit-key", Map.of("origin", "test")));
    });

    assertThat(personRepository.findById(person.id())).isPresent();
    assertThat(countJobs()).isEqualTo(1);
    assertThat(jdbcTemplate.queryForObject("select payload::text from jobs", String.class))
        .contains("\"origin\"")
        .contains("test");
  }

  @Test
  void rollsBackBusinessWriteWhenTransactionFailsAfterPublishing() {
    Person person = person("bob@example.test");

    assertThatThrownBy(() ->
            transactions.executeWithoutResult(status -> {
              personRepository.save(person);
              domainEventPublisher.publish(DomainEvent.of("TYPE", "rollback-key"));
              throw new IllegalStateException("échec métier");
            }))
        .isInstanceOf(IllegalStateException.class);

    assertThat(personRepository.findById(person.id())).isEmpty();
    assertThat(countJobs()).isZero();
  }

  @Test
  void rollsBackBusinessWriteWhenOutboxInsertFails() {
    Person person = person("chloe@example.test");

    assertThatThrownBy(() ->
            transactions.executeWithoutResult(status -> {
              personRepository.save(person);
              domainEventPublisher.publish(
                  new DomainEvent("X".repeat(101), "too-long-type", Map.of()));
            }))
        .isInstanceOf(DataAccessException.class);

    assertThat(personRepository.findById(person.id())).isEmpty();
    assertThat(countJobs()).isZero();
  }

  @Test
  void duplicateDomainEventIsWrittenOnce() {
    transactions.executeWithoutResult(status -> {
      domainEventPublisher.publish(new DomainEvent("TYPE", "same-key", Map.of("n", "1")));
      domainEventPublisher.publish(new DomainEvent("TYPE", "same-key", Map.of("n", "2")));
    });
    transactions.executeWithoutResult(status ->
        domainEventPublisher.publish(new DomainEvent("TYPE", "same-key", Map.of("n", "3"))));

    assertThat(countJobs()).isEqualTo(1);
  }

  @Test
  void refusesPublicationOutsideTransaction() {
    assertThatThrownBy(() -> domainEventPublisher.publish(DomainEvent.of("TYPE", "no-tx")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("transaction");

    assertThat(countJobs()).isZero();
  }

  private Person person(String email) {
    return Person.create("Dupont", "Alice", LocalDate.of(1990, 1, 2), email, null);
  }

  private static JdbcTemplate ownerJdbc() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }

  private long countJobs() {
    Long count = jdbcTemplate.queryForObject("select count(*) from jobs", Long.class);
    return count == null ? 0L : count;
  }
}
