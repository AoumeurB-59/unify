package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Vérification serveur systématique des permissions (ADR 0021) : résout le compte du sujet
 * authentifié, calcule l'union des permissions de ses Profils depuis la matrice et refuse par
 * {@link AccessDeniedException} (403) si le compte est absent, désactivé ou dépourvu de la
 * permission demandée. Chaque refus significatif est consigné dans le journal d'audit (ADR 0030).
 */
public final class IdentityAuthorizationService implements AuthorizationPort {

  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final PermissionMatrixRepository permissions;
  private final AuditLogRecorder auditLog;
  private final AcceptPendingInvitationUseCase acceptPendingInvitation;

  public IdentityAuthorizationService(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PermissionMatrixRepository permissions,
      AuditLogRecorder auditLog,
      AcceptPendingInvitationUseCase acceptPendingInvitation) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.permissions = Objects.requireNonNull(permissions, "permissions");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.acceptPendingInvitation =
        Objects.requireNonNull(acceptPendingInvitation, "acceptPendingInvitation");
  }

  @Override
  public void require(Permission permission) {
    Objects.requireNonNull(permission, "permission");
    String subject = AccountAccess.requireSubject(currentSubject, auditLog);
    UserAccount account = accounts.findBySubject(subject).orElse(null);
    if (account == null) {
      auditLog.recordAccessDenied(AccessDeniedEvents.noAccount(subject));
      throw new AccessDeniedException("Aucun compte actif pour le sujet authentifié");
    }
    AccountAccess.requireActive(subject, account, auditLog);
    account = acceptPendingInvitation.acceptIfPending(subject, account);
    Map<Profile, Set<Permission>> matrix = permissions.findPermissionsByProfile(account.profiles());
    Set<Permission> effective = account.effectivePermissions(matrix);
    if (!effective.contains(permission)) {
      auditLog.recordAccessDenied(
          AccessDeniedEvents.missingPermission(subject, account.personId(), permission));
      throw new AccessDeniedException("Permission requise : " + permission.label());
    }
  }
}
