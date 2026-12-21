package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;

/** Port entrant d'écriture d'une entrée dans le journal d'audit append-only (ADR 0030). */
public interface AuditLogRecorder {

  AuditEntry record(AuditEvent event);
}
