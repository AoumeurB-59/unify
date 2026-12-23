package fr.unify.identity.application;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.application.SessionRevocationPort;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage de révocation des sessions actives d'un Compte utilisateur (déconnexion à distance,
 * ADR 0034), réservé aux détenteurs de la permission {@code identity/account/UPDATE}. Les sessions
 * sont révoquées immédiatement via l'API Admin Keycloak, l'instant de révocation est enregistré
 * pour refuser les jetons émis avant (401) et l'action est tracée dans le journal d'audit.
 */
public class RevokeAccountSessionsUseCase {

  private final UserAccountRepository accounts;
  private final IdentityProviderPort identityProvider;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;
  private final SessionRevocationPort sessionRevocations;

  public RevokeAccountSessionsUseCase(
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog,
      SessionRevocationPort sessionRevocations) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.sessionRevocations = Objects.requireNonNull(sessionRevocations, "sessionRevocations");
  }

  @Transactional
  public void revokeSessions(UUID personId) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_UPDATE);
    UserAccount account =
        accounts.findByPersonId(personId).orElseThrow(() -> new AccountNotFoundException(personId));
    String actor = AccountAudit.requireAuthenticatedActor(currentSubject);
    identityProvider.revokeSessions(account.subject());
    sessionRevocations.revoke(account.subject());
    auditLog.record(AccountAudit.sessionsRevokedEvent(actor, account));
  }
}
