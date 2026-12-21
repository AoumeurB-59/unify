package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.UserAccount;
import java.util.Objects;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accepte l'invitation encore en attente d'un Compte utilisateur au premier accès authentifié de
 * l'invité : la transition de {@code PENDING} à {@code ACCEPTED} est atomique et son événement
 * d'audit est écrit dans la même transaction indépendante, afin qu'un seul {@code
 * INVITATION_ACCEPTED} soit consigné même en cas d'appels concurrents ou de rollback de la
 * transaction appelante.
 */
public class AcceptPendingInvitationUseCase {

  private final UserAccountRepository accounts;
  private final AuditLogRecorder auditLog;

  public AcceptPendingInvitationUseCase(UserAccountRepository accounts, AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public UserAccount acceptIfPending(String subject, UserAccount account) {
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(account, "account");
    if (!account.isInvitationPending()) {
      return account;
    }
    if (!accounts.markInvitationAccepted(account.id())) {
      return account;
    }
    UserAccount accepted = account.acceptInvitation();
    auditLog.record(
        AccountAudit.invitationEvent(subject, AuditEventType.INVITATION_ACCEPTED, accepted));
    return accepted;
  }
}
