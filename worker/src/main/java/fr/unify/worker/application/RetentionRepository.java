package fr.unify.worker.application;

import java.time.Instant;

/** Port sortant de purge des données soumises à la rétention (ADR 0027, ADR 0040). */
public interface RetentionRepository {

  /**
   * Supprime les connexions et journaux techniques antérieurs à {@code cutoff}, ainsi que les
   * demandes de changement d'e-mail expirées à {@code now} (donnée personnelle à durée de vie
   * courte), dans la transaction courante du cas d'usage.
   */
  PurgeOutcome purgeOlderThan(Instant cutoff, Instant now);
}
