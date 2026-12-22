package fr.unify.worker.application;

import fr.unify.worker.domain.Job;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Port sortant de la file de jobs stockée dans PostgreSQL (ADR 0019). */
public interface JobRepository {

  /**
   * Marque échoués les jobs dont les tentatives sont épuisées : jobs restés en cours après
   * expiration du verrou et jobs en attente qui ne peuvent plus être revendiqués.
   */
  int markStaleExhausted(Instant now);

  /**
   * Revendique atomiquement jusqu'à {@code batchSize} jobs dus et disponibles ({@code FOR UPDATE
   * SKIP LOCKED}), en passant leur statut à {@code RUNNING}, en incrémentant leurs tentatives et en
   * posant un verrou jusqu'à {@code now + lockDuration}.
   */
  List<Job> claimDueJobs(Instant now, int batchSize, Duration lockDuration);

  /**
   * Marque un job comme réussi uniquement s'il est toujours {@code RUNNING} avec le nombre de
   * tentatives attendu (transition protégée contre un worker au verrou expiré).
   */
  void markSucceeded(UUID jobId, int expectedAttempts, Instant now);

  /**
   * Remet un job en attente pour une nouvelle tentative uniquement s'il est toujours {@code
   * RUNNING} avec le nombre de tentatives attendu.
   */
  void markPendingForRetry(
      UUID jobId, int expectedAttempts, Instant nextAttemptAt, String error, Instant now);

  /**
   * Marque définitivement un job comme échoué uniquement s'il est toujours {@code RUNNING} avec le
   * nombre de tentatives attendu.
   */
  void markFailed(UUID jobId, int expectedAttempts, String error, Instant now);
}
