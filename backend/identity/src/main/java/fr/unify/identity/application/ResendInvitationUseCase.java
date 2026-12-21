package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de renvoi d'une invitation encore en attente : redéclenche l'e-mail d'action à usage
 * unique émis par Keycloak et trace le renvoi dans le journal d'audit. Une invitation déjà acceptée
 * est refusée.
 */
public class ResendInvitationUseCase {

  private final UserAccountRepository accounts;
  private final IdentityProviderPort identityProvider;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;

  public ResendInvitationUseCase(
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public UserAccount resend(UUID personId) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_UPDATE);
    UserAccount account =
        accounts.findByPersonId(personId).orElseThrow(() -> new AccountNotFoundException(personId));
    if (!account.isInvitationPending()) {
      throw new InvitationAlreadyAcceptedException(personId);
    }
    identityProvider.sendActivationEmail(account.subject());
    String actor =
        currentSubject
            .currentSubject()
            .orElseThrow(() -> new IllegalStateException("Aucun sujet authentifié"));
    auditLog.record(AccountAudit.invitationEvent(actor, AuditEventType.INVITATION_RESENT, account));
    return account;
  }
}
