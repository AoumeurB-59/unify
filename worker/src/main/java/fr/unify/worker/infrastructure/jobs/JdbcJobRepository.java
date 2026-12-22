package fr.unify.worker.infrastructure.jobs;

import fr.unify.worker.application.JobRepository;
import fr.unify.worker.domain.Job;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptateur JDBC de la file de jobs PostgreSQL : revendication atomique par {@code FOR UPDATE SKIP
 * LOCKED}, verrou d'exécution et transitions de statut protégées par le numéro de tentative (ADR
 * 0019).
 */
public class JdbcJobRepository implements JobRepository {

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final TypeReference<Map<String, String>> STRING_MAP = new TypeReference<>() {};

  private static final String CLAIM_SQL =
      """
      with candidates as (
        select id
        from jobs
        where attempts < max_attempts
          and (
            (status = 'PENDING' and scheduled_at <= ?)
            or (status = 'RUNNING' and lock_expires_at is not null and lock_expires_at <= ?)
          )
        order by scheduled_at asc, created_at asc
        for update skip locked
        limit ?
      )
      update jobs job
      set status = 'RUNNING',
          attempts = job.attempts + 1,
          lock_expires_at = ?,
          updated_at = ?,
          last_error = null
      from candidates
      where job.id = candidates.id
      returning job.id, job.type, job.idempotency_key, job.payload::text, job.attempts,
                job.max_attempts
      """;

  private final JdbcTemplate jdbcTemplate;
  private final RowMapper<Job> rowMapper = JdbcJobRepository::mapRow;

  public JdbcJobRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
  }

  @Override
  public int markStaleExhausted(Instant now) {
    return jdbcTemplate.update(
        """
        update jobs
        set status = 'FAILED',
            lock_expires_at = null,
            completed_at = ?,
            updated_at = ?,
            last_error = coalesce(last_error, 'Tentatives épuisées sans issue')
        where attempts >= max_attempts
          and (
            status = 'PENDING'
            or (
              status = 'RUNNING'
              and lock_expires_at is not null
              and lock_expires_at <= ?
            )
          )
        """,
        timestamp(now),
        timestamp(now),
        timestamp(now));
  }

  @Override
  public List<Job> claimDueJobs(Instant now, int batchSize, Duration lockDuration) {
    OffsetDateTime nowValue = timestamp(now);
    return jdbcTemplate.query(
        CLAIM_SQL,
        rowMapper,
        nowValue,
        nowValue,
        batchSize,
        timestamp(now.plus(lockDuration)),
        nowValue);
  }

  @Override
  public void markSucceeded(UUID jobId, int expectedAttempts, Instant now) {
    jdbcTemplate.update(
        """
        update jobs
        set status = 'SUCCEEDED',
            lock_expires_at = null,
            completed_at = ?,
            updated_at = ?,
            last_error = null
        where id = ? and status = 'RUNNING' and attempts = ?
        """,
        timestamp(now),
        timestamp(now),
        jobId,
        expectedAttempts);
  }

  @Override
  public void markPendingForRetry(
      UUID jobId, int expectedAttempts, Instant nextAttemptAt, String error, Instant now) {
    jdbcTemplate.update(
        """
        update jobs
        set status = 'PENDING',
            lock_expires_at = null,
            scheduled_at = ?,
            updated_at = ?,
            last_error = ?
        where id = ? and status = 'RUNNING' and attempts = ?
        """,
        timestamp(nextAttemptAt),
        timestamp(now),
        error,
        jobId,
        expectedAttempts);
  }

  @Override
  public void markFailed(UUID jobId, int expectedAttempts, String error, Instant now) {
    jdbcTemplate.update(
        """
        update jobs
        set status = 'FAILED',
            lock_expires_at = null,
            completed_at = ?,
            updated_at = ?,
            last_error = ?
        where id = ? and status = 'RUNNING' and attempts = ?
        """,
        timestamp(now),
        timestamp(now),
        error,
        jobId,
        expectedAttempts);
  }

  private static OffsetDateTime timestamp(Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }

  private static Job mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
    String payload = resultSet.getString("payload");
    Map<String, String> parsed =
        Objects.requireNonNull(JSON.readValue(payload, STRING_MAP), "payload");
    return new Job(
        resultSet.getObject("id", UUID.class),
        resultSet.getString("type"),
        resultSet.getString("idempotency_key"),
        parsed,
        resultSet.getInt("attempts"),
        resultSet.getInt("max_attempts"));
  }
}
