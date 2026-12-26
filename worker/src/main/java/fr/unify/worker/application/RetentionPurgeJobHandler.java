package fr.unify.worker.application;

import fr.unify.shared.application.PeriodicJobType;
import fr.unify.worker.domain.Job;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Purge périodique de l'historique des connexions et des journaux techniques de plus de 6 mois tout
 * en conservant les données récentes (ADR 0027). Le traitement est idempotent : une nouvelle
 * exécution sur le même instant ne supprime aucune ligne supplémentaire. La frontière
 * transactionnelle est portée par la couche application (ADR 0035).
 */
public class RetentionPurgeJobHandler implements JobHandler {

  private static final int RETENTION_MONTHS = 6;

  private final RetentionRepository retentionRepository;
  private final Clock clock;
  private final WorkerLog log;

  public RetentionPurgeJobHandler(
      RetentionRepository retentionRepository, Clock clock, WorkerLog log) {
    this.retentionRepository = Objects.requireNonNull(retentionRepository, "retentionRepository");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.log = Objects.requireNonNull(log, "log");
  }

  @Override
  public String type() {
    return PeriodicJobType.PURGE_RETENTION.name();
  }

  @Override
  @Transactional
  public void handle(Job job) {
    Instant now = clock.instant();
    Instant cutoff =
        OffsetDateTime.ofInstant(now, ZoneOffset.UTC).minusMonths(RETENTION_MONTHS).toInstant();
    PurgeOutcome outcome = retentionRepository.purgeOlderThan(cutoff, now);
    log.info(
        "Purge de rétention avant {} (demandes expirées au {}) : {} connexion(s), {} journal(aux)"
            + " technique(s) et {} demande(s) de changement d'e-mail supprimé(s).",
        cutoff,
        now,
        outcome.connectionHistoryDeleted(),
        outcome.technicalLogsDeleted(),
        outcome.emailChangeRequestsDeleted());
  }
}
