package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de suppression définitive d'un Compte utilisateur (ADR 0027, ticket 11), réservé aux
 * détenteurs de la permission {@code identity/account/DELETE}. L'utilisateur est d'abord supprimé
 * dans Keycloak via l'API Admin, puis le Compte utilisateur et ses Profils sont supprimés dans
 * l'application : aucun état n'est modifié si Keycloak est indisponible. La suppression est tracée
 * dans le journal d'audit append-only, qui conserve la référence pseudonymisée de la Personne.
 */
public class DeleteUserAccountUseCase {

  private final UserAccountRepository accounts;
  private final IdentityProviderPort identityProvider;
  private final EmailChangeRequestRepository emailChanges;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;

  public DeleteUserAccountUseCase(
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      EmailChangeRequestRepository emailChanges,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.emailChanges = Objects.requireNonNull(emailChanges, "emailChanges");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public void delete(UUID personId) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_DELETE);
    UserAccount account =
        accounts.findByPersonId(personId).orElseThrow(() -> new AccountNotFoundException(personId));
    String actor = AccountAudit.requireAuthenticatedActor(currentSubject);
    identityProvider.deleteUser(account.subject());
    accounts.delete(account);
    emailChanges.deleteByPersonId(personId);
    auditLog.record(AccountAudit.profilesEvent(actor, AuditEventType.ACCOUNT_DELETED, account));
  }
}
