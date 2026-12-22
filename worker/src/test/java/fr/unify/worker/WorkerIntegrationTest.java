package fr.unify.worker;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.AuditLogRepository;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.infrastructure.persistence.JdbcAuditLogRepositoryAdapter;
import fr.unify.shared.application.DomainEvent;
import fr.unify.shared.application.DomainEventPublisher;
import fr.unify.shared.application.PeriodicJobType;
import fr.unify.worker.application.JobHandler;
import fr.unify.worker.application.JobRepository;
import fr.unify.worker.domain.Job;
import fr.unify.worker.infrastructure.jobs.ScheduledJobPoller;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Vérifie sur PostgreSQL que le worker séparé consomme les jobs de l'outbox : anti-doublon, reprise
 * après erreur, limite de tentatives, idempotence, purge de rétention à 6 mois et détection d'une
 * altération du journal d'audit (ADR 0019, ADR 0027, ADR 0030, ADR 0036).
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
      "unify.worker.scheduling.enabled=false",
      "unify.jobs.max-attempts=3",
      "unify.worker.jobs.retry-delay-seconds=1",
      "unify.worker.jobs.batch-size=10",
      "unify.worker.jobs.lock-duration-seconds=60",
      "unify.worker.periodic.interval-seconds=86400"
    })
@Import(WorkerIntegrationTest.TestJobsConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkerIntegrationTest {

  private static final Instant NOW = Instant.parse("2030-01-15T12:00:00Z");
  private static final AdjustableClock CLOCK = new AdjustableClock(NOW);
  private static final FlakyJobHandler FLAKY = new FlakyJobHandler();
  private static final FailingJobHandler FAILING = new FailingJobHandler();
  private static final OtlpCaptureServer OTLP = new OtlpCaptureServer();

  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
  private static final JdbcTemplate OWNER_JDBC;

  static {
    POSTGRES.start();
    try {
      TestDatabase.createAppRole(POSTGRES);
    } catch (SQLException exception) {
      throw new IllegalStateException("Création du rôle applicatif impossible", exception);
    }
    TestDatabase.migrate(POSTGRES);
    OWNER_JDBC = TestDatabase.ownerJdbc(POSTGRES);
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", () -> TestDatabase.APP_USER);
    registry.add("spring.datasource.password", () -> TestDatabase.APP_PASSWORD);
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
  }

  @AfterAll
  static void tearDown() {
    POSTGRES.stop();
    OTLP.close();
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class TestJobsConfiguration {

    @Bean
    @Primary
    Clock adjustableWorkerClock() {
      return CLOCK;
    }

    @Bean
    JobHandler flakyJobHandler() {
      return FLAKY;
    }

    @Bean
    JobHandler failingJobHandler() {
      return FAILING;
    }
  }

  static final class AdjustableClock extends Clock {

    private volatile Instant instant;

    AdjustableClock(Instant initial) {
      this.instant = initial;
    }

    void set(Instant value) {
      this.instant = value;
    }

    void advance(Duration duration) {
      this.instant = this.instant.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }

  static final class FlakyJobHandler implements JobHandler {

    static final String TYPE = "TEST_FLAKY";
    private final AtomicInteger calls = new AtomicInteger();

    @Override
    public String type() {
      return TYPE;
    }

    @Override
    public void handle(Job job) {
      int call = calls.incrementAndGet();
      if (call <= 2) {
        throw new IllegalStateException("panne temporaire " + call);
      }
    }

    int calls() {
      return calls.get();
    }

    void reset() {
      calls.set(0);
    }
  }

  static final class FailingJobHandler implements JobHandler {

    static final String TYPE = "TEST_FAILING";
    private final AtomicInteger calls = new AtomicInteger();

    @Override
    public String type() {
      return TYPE;
    }

    @Override
    public void handle(Job job) {
      calls.incrementAndGet();
      throw new IllegalStateException("échec définitif");
    }

    int calls() {
      return calls.get();
    }

    void reset() {
      calls.set(0);
    }
  }

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private DomainEventPublisher domainEventPublisher;
  @Autowired private PlatformTransactionManager transactionManager;
  @Autowired private ScheduledJobPoller scheduledJobPoller;
  @Autowired private JobRepository jobRepository;

  @BeforeEach
  void setUp() {
    CLOCK.set(NOW);
    jdbcTemplate.update("delete from jobs");
    jdbcTemplate.update("delete from connection_history");
    jdbcTemplate.update("delete from technical_logs");
    OWNER_JDBC.update("delete from audit_logs");
    FLAKY.reset();
    FAILING.reset();
  }

  @Test
  void runsWithApplicationRoleAndAppliesMigrations() {
    Boolean isSuperuser =
        jdbcTemplate.queryForObject(
            "select rolsuper from pg_roles where rolname = current_user", Boolean.class);
    Integer applied =
        OWNER_JDBC.queryForObject(
            "select count(*) from flyway_schema_history where version = '12' and success = true",
            Integer.class);

    assertThat(isSuperuser).isFalse();
    assertThat(applied).isEqualTo(1);
  }

  @Test
  void periodicSchedulerEnqueuesOncePurgesOverSixMonthsIdempotentlyAndKeepsRecentData() {
    Instant cutoff = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusMonths(6).toInstant();
    insertConnection(cutoff.minusSeconds(1), "old");
    insertConnection(cutoff, "boundary");
    insertConnection(cutoff.plusSeconds(1), "recent");
    insertTechnicalLog(cutoff.minusSeconds(1), "old");
    insertTechnicalLog(cutoff, "boundary");
    insertTechnicalLog(cutoff.plusSeconds(1), "recent");

    scheduledJobPoller.enqueuePeriodicJobs();
    scheduledJobPoller.enqueuePeriodicJobs();

    assertThat(countJobs()).isEqualTo(2);
    assertThat(jdbcTemplate.queryForList("select type from jobs", String.class))
        .containsExactlyInAnyOrder("PURGE_RETENTION", "VERIFY_AUDIT_CHAIN");

    scheduledJobPoller.pollJobs();

    assertThat(jdbcTemplate.queryForList("select status from jobs", String.class))
        .containsOnly("SUCCEEDED");
    assertThat(jdbcTemplate.queryForList("select attempts from jobs", Integer.class))
        .containsOnly(1);
    assertThat(connectionActors()).containsExactlyInAnyOrder("boundary", "recent");
    assertThat(technicalLogMessages()).containsExactlyInAnyOrder("boundary", "recent");

    // Re-exécution idempotente du même job (rejeu après reprise) : aucune donnée récente perdue.
    jdbcTemplate.update(
        """
        update jobs
        set status = 'PENDING', lock_expires_at = null, scheduled_at = now(), completed_at = null,
            last_error = null
        where type = 'PURGE_RETENTION'
        """);
    scheduledJobPoller.pollJobs();

    Map<String, Object> purged = jobByType("PURGE_RETENTION");
    assertThat(purged.get("status")).isEqualTo("SUCCEEDED");
    assertThat(purged.get("attempts")).isEqualTo(2);
    assertThat(connectionActors()).containsExactlyInAnyOrder("boundary", "recent");
    assertThat(technicalLogMessages()).containsExactlyInAnyOrder("boundary", "recent");
  }

  @Test
  void duplicateDomainEventProducesASingleJob() {
    DomainEvent event = DomainEvent.of("TYPE", "duplicate-key");
    publish(event);
    publish(event);

    assertThat(countJobs()).isEqualTo(1);
  }

  @Test
  void retriesTransientFailureUntilSuccess() {
    publish(DomainEvent.of(FlakyJobHandler.TYPE, "flaky-key"));

    scheduledJobPoller.pollJobs();
    Map<String, Object> firstAttempt = jobByKey("flaky-key");
    assertThat(firstAttempt.get("status")).isEqualTo("PENDING");
    assertThat(firstAttempt.get("attempts")).isEqualTo(1);
    assertThat(firstAttempt.get("last_error").toString()).contains("panne temporaire 1");
    assertThat(FLAKY.calls()).isEqualTo(1);

    CLOCK.advance(Duration.ofSeconds(1));
    scheduledJobPoller.pollJobs();
    Map<String, Object> secondAttempt = jobByKey("flaky-key");
    assertThat(secondAttempt.get("status")).isEqualTo("PENDING");
    assertThat(secondAttempt.get("attempts")).isEqualTo(2);
    assertThat(secondAttempt.get("last_error").toString()).contains("panne temporaire 2");
    assertThat(FLAKY.calls()).isEqualTo(2);

    CLOCK.advance(Duration.ofSeconds(1));
    scheduledJobPoller.pollJobs();
    Map<String, Object> succeeded = jobByKey("flaky-key");
    assertThat(succeeded.get("status")).isEqualTo("SUCCEEDED");
    assertThat(succeeded.get("attempts")).isEqualTo(3);
    assertThat(succeeded.get("last_error")).isNull();
    assertThat(FLAKY.calls()).isEqualTo(3);

    scheduledJobPoller.pollJobs();
    assertThat(jobByKey("flaky-key").get("attempts")).isEqualTo(3);
    assertThat(FLAKY.calls()).isEqualTo(3);
  }

  @Test
  void stopsRetryingAfterMaxAttemptsAndMarksJobFailed() {
    publish(DomainEvent.of(FailingJobHandler.TYPE, "failing-key"));

    scheduledJobPoller.pollJobs();
    CLOCK.advance(Duration.ofSeconds(1));
    scheduledJobPoller.pollJobs();
    CLOCK.advance(Duration.ofSeconds(1));
    scheduledJobPoller.pollJobs();

    Map<String, Object> job = jobByKey("failing-key");
    assertThat(job.get("status")).isEqualTo("FAILED");
    assertThat(job.get("attempts")).isEqualTo(3);
    assertThat(job.get("max_attempts")).isEqualTo(3);
    assertThat(job.get("last_error").toString()).contains("échec définitif");
    assertThat(FAILING.calls()).isEqualTo(3);

    scheduledJobPoller.pollJobs();
    assertThat(FAILING.calls()).isEqualTo(3);
    assertThat(jobByKey("failing-key").get("status")).isEqualTo("FAILED");
  }

  @Test
  void failsUnknownJobTypeAfterMaxAttempts() {
    publish(DomainEvent.of("TYPE_INCONNU", "unknown-key"));

    scheduledJobPoller.pollJobs();
    CLOCK.advance(Duration.ofSeconds(1));
    scheduledJobPoller.pollJobs();
    CLOCK.advance(Duration.ofSeconds(1));
    scheduledJobPoller.pollJobs();

    Map<String, Object> job = jobByKey("unknown-key");
    assertThat(job.get("status")).isEqualTo("FAILED");
    assertThat(job.get("last_error").toString())
        .contains("Type de job inconnu")
        .contains("TYPE_INCONNU");
  }

  @Test
  void recoversJobLeftRunningAfterWorkerCrash() {
    publish(DomainEvent.of(PeriodicJobType.PURGE_RETENTION.name(), "crash-key"));
    jdbcTemplate.update(
        "update jobs set status = 'RUNNING', attempts = 1, lock_expires_at = ? where idempotency_key = 'crash-key'",
        OffsetDateTime.ofInstant(NOW.minusSeconds(1), ZoneOffset.UTC));

    scheduledJobPoller.pollJobs();

    Map<String, Object> job = jobByKey("crash-key");
    assertThat(job.get("status")).isEqualTo("SUCCEEDED");
    assertThat(job.get("attempts")).isEqualTo(2);
  }

  @Test
  void failsStaleRunningJobOnceAttemptsAreExhausted() {
    publish(DomainEvent.of(PeriodicJobType.PURGE_RETENTION.name(), "exhausted-key"));
    jdbcTemplate.update(
        """
        update jobs
        set status = 'RUNNING', attempts = 3, max_attempts = 3, lock_expires_at = ?
        where idempotency_key = 'exhausted-key'
        """,
        OffsetDateTime.ofInstant(NOW.minusSeconds(1), ZoneOffset.UTC));

    scheduledJobPoller.pollJobs();

    Map<String, Object> job = jobByKey("exhausted-key");
    assertThat(job.get("status")).isEqualTo("FAILED");
    assertThat(job.get("attempts")).isEqualTo(3);
    assertThat(job.get("last_error").toString()).contains("Tentatives épuisées");
  }

  @Test
  void repairsPendingJobWhoseAttemptsAreExhausted() {
    publish(DomainEvent.of(PeriodicJobType.PURGE_RETENTION.name(), "stuck-pending-key"));
    jdbcTemplate.update(
        """
        update jobs
        set status = 'PENDING', attempts = 3, max_attempts = 3, scheduled_at = now()
        where idempotency_key = 'stuck-pending-key'
        """);

    scheduledJobPoller.pollJobs();

    Map<String, Object> job = jobByKey("stuck-pending-key");
    assertThat(job.get("status")).isEqualTo("FAILED");
    assertThat(job.get("last_error").toString()).contains("Tentatives épuisées");
  }

  @Test
  void preventsConcurrentDuplicateClaimAndStaleWorkerOverwrite() {
    publish(DomainEvent.of(FailingJobHandler.TYPE, "lease-key"));

    List<Job> firstClaim = jobRepository.claimDueJobs(NOW, 1, Duration.ofSeconds(60));
    assertThat(firstClaim).hasSize(1);
    Job staleJob = firstClaim.get(0);
    assertThat(staleJob.attempts()).isEqualTo(1);

    assertThat(jobRepository.claimDueJobs(NOW, 1, Duration.ofSeconds(60))).isEmpty();

    jdbcTemplate.update(
        "update jobs set lock_expires_at = ? where id = ?",
        OffsetDateTime.ofInstant(NOW.minusSeconds(1), ZoneOffset.UTC),
        staleJob.id());
    List<Job> secondClaim = jobRepository.claimDueJobs(NOW, 1, Duration.ofSeconds(60));
    assertThat(secondClaim).hasSize(1);
    Job currentJob = secondClaim.get(0);
    assertThat(currentJob.attempts()).isEqualTo(2);

    jobRepository.markSucceeded(staleJob.id(), staleJob.attempts(), NOW);
    jobRepository.markPendingForRetry(
        staleJob.id(), staleJob.attempts(), NOW.plusSeconds(1), "worker expiré", NOW);
    assertThat(jobByKey("lease-key").get("status")).isEqualTo("RUNNING");
    assertThat(jobByKey("lease-key").get("attempts")).isEqualTo(2);
    assertThat(jobByKey("lease-key").get("last_error")).isNull();

    jdbcTemplate.update(
        "update jobs set lock_expires_at = ? where id = ?",
        OffsetDateTime.ofInstant(NOW.minusSeconds(1), ZoneOffset.UTC),
        currentJob.id());
    scheduledJobPoller.pollJobs();

    Map<String, Object> failed = jobByKey("lease-key");
    assertThat(failed.get("status")).isEqualTo("FAILED");
    assertThat(failed.get("attempts")).isEqualTo(3);
    assertThat(failed.get("last_error").toString()).contains("échec définitif");

    jobRepository.markPendingForRetry(
        staleJob.id(), staleJob.attempts(), NOW.plusSeconds(1), "worker expiré", NOW);
    jobRepository.markSucceeded(staleJob.id(), staleJob.attempts(), NOW);
    Map<String, Object> afterStale = jobByKey("lease-key");
    assertThat(afterStale.get("status")).isEqualTo("FAILED");
    assertThat(afterStale.get("attempts")).isEqualTo(3);
    assertThat(afterStale.get("last_error").toString()).contains("échec définitif");
    assertThat(currentJob.id()).isEqualTo(staleJob.id());
  }

  @Test
  void verifiesValidAuditChainAndSignalsTampering() {
    AuditLogRepository auditRepository = new JdbcAuditLogRepositoryAdapter(OWNER_JDBC);
    AuditEntry first =
        AuditEntry.create(
            UUID.randomUUID(),
            Instant.parse("2026-06-15T10:00:00Z"),
            "system",
            AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED,
            null,
            "corr-1",
            Map.of(),
            null);
    AuditEntry savedFirst = auditRepository.append(first);
    AuditEntry second =
        AuditEntry.create(
            UUID.randomUUID(),
            Instant.parse("2026-06-15T10:00:01Z"),
            "subject",
            AuditEventType.ACCESS_DENIED,
            null,
            "corr-2",
            Map.of("reason", "TEST"),
            savedFirst.hash());
    AuditEntry savedSecond = auditRepository.append(second);

    publish(DomainEvent.of(PeriodicJobType.VERIFY_AUDIT_CHAIN.name(), "verify-valid"));
    scheduledJobPoller.pollJobs();
    assertThat(jobByKey("verify-valid").get("status")).isEqualTo("SUCCEEDED");

    OWNER_JDBC.update(
        "update audit_logs set actor = 'intrus' where sequence = ?", savedSecond.sequence());

    publish(DomainEvent.of(PeriodicJobType.VERIFY_AUDIT_CHAIN.name(), "verify-tampered"));
    scheduledJobPoller.pollJobs();
    CLOCK.advance(Duration.ofSeconds(1));
    scheduledJobPoller.pollJobs();
    CLOCK.advance(Duration.ofSeconds(1));
    scheduledJobPoller.pollJobs();

    Map<String, Object> tampered = jobByKey("verify-tampered");
    assertThat(tampered.get("status")).isEqualTo("FAILED");
    assertThat(tampered.get("attempts")).isEqualTo(3);
    assertThat(tampered.get("last_error").toString())
        .contains("Chaîne d'audit altérée")
        .contains("séquence " + savedSecond.sequence())
        .contains(savedSecond.id().toString())
        .contains("entry_hash");
  }

  private void publish(DomainEvent event) {
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(status -> domainEventPublisher.publish(event));
  }

  private void insertConnection(Instant occurredAt, String actor) {
    jdbcTemplate.update(
        """
        insert into connection_history (occurred_at, actor, event_type, correlation_id)
        values (?, ?, 'LOGIN_SUCCEEDED', 'corr-test')
        """,
        OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC),
        actor);
  }

  private void insertTechnicalLog(Instant occurredAt, String message) {
    jdbcTemplate.update(
        """
        insert into technical_logs (occurred_at, level, logger, message)
        values (?, 'INFO', 'fr.unify.test', ?)
        """,
        OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC),
        message);
  }

  private java.util.List<String> connectionActors() {
    return jdbcTemplate.queryForList(
        "select actor from connection_history order by actor", String.class);
  }

  private java.util.List<String> technicalLogMessages() {
    return jdbcTemplate.queryForList(
        "select message from technical_logs order by message", String.class);
  }

  private Map<String, Object> jobByKey(String key) {
    return jdbcTemplate.queryForMap(
        "select id, status, attempts, max_attempts, last_error from jobs where idempotency_key = ?",
        key);
  }

  private Map<String, Object> jobByType(String type) {
    return jdbcTemplate.queryForMap(
        "select id, status, attempts, max_attempts, last_error from jobs where type = ?", type);
  }

  private long countJobs() {
    Long count = jdbcTemplate.queryForObject("select count(*) from jobs", Long.class);
    return count == null ? 0L : count;
  }
}
