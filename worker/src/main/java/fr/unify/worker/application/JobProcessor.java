package fr.unify.worker.application;

import fr.unify.worker.domain.Job;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Consomme les jobs dus de la table PostgreSQL : chaque job est revendiqué atomiquement avec son
 * propre verrou, exécuté par un {@link JobHandler} idempotent, repris après erreur dans la limite
 * de {@code max_attempts} et marqué définitivement échoué au-delà (ADR 0019, ADR 0036). Les
 * transitions sont conditionnées au numéro de tentative revendiqué afin qu'un worker dont le verrou
 * a expiré ne puisse pas écraser l'état d'une tentative plus récente.
 */
public final class JobProcessor {

  private final JobRepository repository;
  private final Map<String, JobHandler> handlers;
  private final Clock clock;
  private final WorkerLog log;
  private final int batchSize;
  private final Duration lockDuration;
  private final Duration retryDelay;

  public JobProcessor(
      JobRepository repository,
      List<JobHandler> handlers,
      Clock clock,
      WorkerLog log,
      int batchSize,
      Duration lockDuration,
      Duration retryDelay) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.handlers =
        Objects.requireNonNull(handlers, "handlers").stream()
            .collect(Collectors.toUnmodifiableMap(JobHandler::type, Function.identity()));
    this.clock = Objects.requireNonNull(clock, "clock");
    this.log = Objects.requireNonNull(log, "log");
    this.batchSize = Math.max(1, batchSize);
    this.lockDuration = Objects.requireNonNull(lockDuration, "lockDuration");
    this.retryDelay = Objects.requireNonNull(retryDelay, "retryDelay");
  }

  /** Revendique et exécute un lot de jobs dus ; retourne le nombre de jobs traités. */
  public int processDueJobs() {
    repository.markStaleExhausted(clock.instant());
    int processed = 0;
    while (processed < batchSize) {
      List<Job> claimed = repository.claimDueJobs(clock.instant(), 1, lockDuration);
      if (claimed.isEmpty()) {
        break;
      }
      processed++;
      processJob(claimed.get(0));
    }
    return processed;
  }

  private void processJob(Job job) {
    JobHandler handler = handlers.get(job.type());
    if (handler == null) {
      fail(job, "Type de job inconnu : " + job.type(), clock.instant());
      return;
    }
    try {
      handler.handle(job);
      repository.markSucceeded(job.id(), job.attempts(), clock.instant());
    } catch (RuntimeException exception) {
      fail(job, describe(exception), clock.instant());
    }
  }

  private void fail(Job job, String error, Instant now) {
    if (job.attempts() >= job.maxAttempts()) {
      repository.markFailed(job.id(), job.attempts(), error, now);
      log.error(
          "Job {} ({}) échoué définitivement après {} tentative(s) : {}",
          job.id(),
          job.type(),
          job.attempts(),
          error);
      return;
    }
    repository.markPendingForRetry(job.id(), job.attempts(), now.plus(retryDelay), error, now);
    log.warn(
        "Job {} ({}) en échec à la tentative {}/{} ; reprise planifiée : {}",
        job.id(),
        job.type(),
        job.attempts(),
        job.maxAttempts(),
        error);
  }

  private static String describe(RuntimeException exception) {
    return exception.getClass().getSimpleName() + " : " + exception.getMessage();
  }
}
