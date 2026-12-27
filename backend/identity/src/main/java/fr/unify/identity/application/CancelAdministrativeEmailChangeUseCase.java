package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeRequest;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage d'annulation par l'administration de la demande de changement d'e-mail en attente
 * d'une Personne : idempotent (`204`) ; seule l'annulation effective d'une demande existante écrit
 * `PERSON_EMAIL_CHANGE_CANCELLED` avec l'acteur administrateur dans la même transaction.
 */
public class CancelAdministrativeEmailChangeUseCase {

  private final EmailChangeRequestRepository requests;
  private final AuditLogRecorder auditLog;
  private final Clock clock;

  public CancelAdministrativeEmailChangeUseCase(
      EmailChangeRequestRepository requests, AuditLogRecorder auditLog, Clock clock) {
    this.requests = Objects.requireNonNull(requests, "requests");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Transactional
  public void cancel(UUID personId, String actor) {
    Objects.requireNonNull(personId, "personId");
    Objects.requireNonNull(actor, "actor");
    requests.deleteExpired(clock.instant());
    Optional<EmailChangeRequest> existing = requests.findByPersonId(personId);
    if (existing.isEmpty()) {
      return;
    }
    requests.deleteByPersonId(personId);
    auditLog.record(
        new AuditEvent(
            actor,
            AuditEventType.PERSON_EMAIL_CHANGE_CANCELLED,
            personId,
            Map.of("channel", existing.get().channel().name())));
  }
}
