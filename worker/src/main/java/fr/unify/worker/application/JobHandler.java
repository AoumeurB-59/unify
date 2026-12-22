package fr.unify.worker.application;

import fr.unify.worker.domain.Job;

/** Traitement idempotent d'un type de job consommé par le worker. */
public interface JobHandler {

  /** Type de job pris en charge (par exemple {@code PURGE_RETENTION}). */
  String type();

  /** Exécute le traitement ; une exception déclenche une reprise bornée par max_attempts. */
  void handle(Job job);
}
