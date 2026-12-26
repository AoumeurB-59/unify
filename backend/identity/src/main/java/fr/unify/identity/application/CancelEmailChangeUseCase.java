package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.UserAccount;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage self-service d'annulation de la demande de changement d'e-mail en attente : jeton
 * valide et Compte utilisateur actif, aucune permission matricielle. Idempotent (`204`) ; seule une
 * annulation effective d'une demande existante écrit `PERSON_EMAIL_CHANGE_CANCELLED` dans la même
 * transaction.
 */
public class CancelEmailChangeUseCase {

  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final EmailChangeRequestRepository requests;
  private final AuditLogRecorder auditLog;
  private final Clock clock;

  public CancelEmailChangeUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      EmailChangeRequestRepository requests,
      AuditLogRecorder auditLog,
      Clock clock) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.requests = Objects.requireNonNull(requests, "requests");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Transactional
  public void cancel() {
    String subject = AccountAccess.requireSubject(currentSubject, auditLog);
    UserAccount account =
        accounts.findBySubject(subject).orElseThrow(() -> new AccountNotFoundException(subject));
    AccountAccess.requireActive(subject, account, auditLog);
    requests.deleteExpired(clock.instant());
    Optional<EmailChangeRequest> existing = requests.findByPersonId(account.personId());
    if (existing.isEmpty()) {
      return;
    }
    requests.deleteByPersonId(account.personId());
    auditLog.record(
        new AuditEvent(
            subject,
            AuditEventType.PERSON_EMAIL_CHANGE_CANCELLED,
            account.personId(),
            Map.of("channel", existing.get().channel().name())));
  }
}
