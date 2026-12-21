package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de réactivation d'un Compte utilisateur désactivé (ADR 0021, ADR 0034), réservé aux
 * détenteurs de la permission {@code identity/account/UPDATE}. L'utilisateur est réactivé dans
 * Keycloak puis dans l'application ; la réactivation est tracée dans le journal d'audit. Aucun état
 * n'est modifié si l'API Admin Keycloak est indisponible.
 */
public class ReactivateAccountUseCase {

  private final UserAccountRepository accounts;
  private final IdentityProviderPort identityProvider;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;

  public ReactivateAccountUseCase(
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
  public UserAccount reactivate(UUID personId) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_UPDATE);
    UserAccount account =
        accounts.findByPersonId(personId).orElseThrow(() -> new AccountNotFoundException(personId));
    if (account.isActive()) {
      throw new AccountAlreadyActiveException(personId);
    }
    String actor = AccountAudit.requireAuthenticatedActor(currentSubject);
    identityProvider.enableUser(account.subject());
    UserAccount saved = accounts.save(account.reactivate());
    auditLog.record(
        AccountAudit.statusChangedEvent(actor, AuditEventType.ACCOUNT_REACTIVATED, saved));
    return saved;
  }
}
