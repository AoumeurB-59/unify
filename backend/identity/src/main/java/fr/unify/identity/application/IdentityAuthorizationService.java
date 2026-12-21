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

  public IdentityAuthorizationService(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PermissionMatrixRepository permissions,
      AuditLogRecorder auditLog) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.permissions = Objects.requireNonNull(permissions, "permissions");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Override
  public void require(Permission permission) {
    Objects.requireNonNull(permission, "permission");
    String subject = currentSubject.currentSubject().orElse(null);
    if (subject == null) {
      auditLog.record(AccessDeniedEvents.unauthenticated());
      throw new AccessDeniedException("Aucun utilisateur authentifié");
    }
    UserAccount account = accounts.findBySubject(subject).orElse(null);
    if (account == null) {
      auditLog.record(AccessDeniedEvents.noAccount(subject));
      throw new AccessDeniedException("Aucun compte actif pour le sujet authentifié");
    }
    if (!account.isActive()) {
      auditLog.record(AccessDeniedEvents.accountDisabled(subject, account.personId()));
      throw new AccessDeniedException("Compte désactivé");
    }
    Map<Profile, Set<Permission>> matrix = permissions.findPermissionsByProfile(account.profiles());
    Set<Permission> effective = account.effectivePermissions(matrix);
    if (!effective.contains(permission)) {
      auditLog.record(
          AccessDeniedEvents.missingPermission(subject, account.personId(), permission));
      throw new AccessDeniedException(
          "Permission requise : "
              + permission.module()
              + "/"
              + permission.feature()
              + "/"
              + permission.action());
    }
  }
}
