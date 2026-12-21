package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;

/** Port entrant d'écriture d'une entrée dans le journal d'audit append-only (ADR 0030). */
public interface AuditLogRecorder {

  /** Enregistre une action dans la transaction courante (annulée si celle-ci rolls back). */
  AuditEntry record(AuditEvent event);

  /**
   * Enregistre un refus d'accès dans une transaction indépendante afin que l'entrée ne soit pas
   * annulée par le rollback de la transaction appelante (l'exception de refus étant levée ensuite).
   */
  AuditEntry recordAccessDenied(AuditEvent event);
}
