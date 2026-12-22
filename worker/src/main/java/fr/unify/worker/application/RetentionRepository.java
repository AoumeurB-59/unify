package fr.unify.worker.application;

import java.time.Instant;

/** Port sortant de purge des données soumises à la rétention de 6 mois (ADR 0027). */
public interface RetentionRepository {

  /**
   * Supprime les connexions et journaux techniques antérieurs à {@code cutoff} dans la transaction
   * courante du cas d'usage.
   */
  PurgeOutcome purgeOlderThan(Instant cutoff);
}
