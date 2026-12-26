package fr.unify.worker.infrastructure.jobs;

import fr.unify.worker.application.PurgeOutcome;
import fr.unify.worker.application.RetentionRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Adaptateur JDBC de purge des tables soumises à la rétention (ADR 0027) et des demandes de
 * changement d'e-mail expirées (ADR 0040). Il participe à la transaction ouverte par le cas d'usage
 * applicatif.
 */
public class JdbcRetentionRepository implements RetentionRepository {

  private final JdbcTemplate jdbcTemplate;

  public JdbcRetentionRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
  }

  @Override
  public PurgeOutcome purgeOlderThan(Instant cutoff, Instant now) {
    OffsetDateTime cutoffValue = OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC);
    OffsetDateTime nowValue = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
    int connections =
        jdbcTemplate.update("delete from connection_history where occurred_at < ?", cutoffValue);
    int technicalLogs =
        jdbcTemplate.update("delete from technical_logs where occurred_at < ?", cutoffValue);
    int emailChanges =
        jdbcTemplate.update("delete from email_change_requests where expires_at <= ?", nowValue);
    return new PurgeOutcome(connections, technicalLogs, emailChanges);
  }
}
