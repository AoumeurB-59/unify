package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enregistre une action sensible dans le journal d'audit append-only : acquiert le verrou de chaîne
 * dans la transaction courante, pseudonymise la Personne référencée, corrèle l'entrée à la trace
 * courante et la chaîne au hachage de l'entrée précédente (ADR 0030).
 */
public class RecordAuditEntryUseCase implements AuditLogRecorder {

  private final AuditLogRepository repository;
  private final PersonPseudonymizer pseudonymizer;
  private final CorrelationIdPort correlationIds;
  private final Clock clock;

  public RecordAuditEntryUseCase(
      AuditLogRepository repository,
      PersonPseudonymizer pseudonymizer,
      CorrelationIdPort correlationIds,
      Clock clock) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.pseudonymizer = Objects.requireNonNull(pseudonymizer, "pseudonymizer");
    this.correlationIds = Objects.requireNonNull(correlationIds, "correlationIds");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Transactional
  @Override
  public AuditEntry record(AuditEvent event) {
    return recordEntry(event);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  @Override
  public AuditEntry recordAccessDenied(AuditEvent event) {
    return recordEntry(event);
  }

  private AuditEntry recordEntry(AuditEvent event) {
    Objects.requireNonNull(event, "event");
    repository.lockForAppend();
    String previousHash = repository.findLast().map(AuditEntry::hash).orElse(null);
    String personPseudonym =
        event.personId() == null ? null : pseudonymizer.pseudonymize(event.personId());
    // PostgreSQL stocke les horodatages à la microseconde près : on tronque pour que le hachage
    // recalculé après relecture corresponde exactement.
    Instant sourceInstant = event.occurredAt() == null ? clock.instant() : event.occurredAt();
    Instant occurredAt = sourceInstant.truncatedTo(ChronoUnit.MICROS);
    AuditEntry entry =
        AuditEntry.create(
            UUID.randomUUID(),
            occurredAt,
            event.actor(),
            event.eventType(),
            personPseudonym,
            correlationIds.currentCorrelationId(),
            event.details(),
            previousHash);
    return repository.append(entry);
  }
}
