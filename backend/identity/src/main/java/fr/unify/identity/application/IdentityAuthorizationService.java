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
 * permission demandée.
 */
public final class IdentityAuthorizationService implements AuthorizationPort {

  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final PermissionMatrixRepository permissions;

  public IdentityAuthorizationService(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PermissionMatrixRepository permissions) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.permissions = Objects.requireNonNull(permissions, "permissions");
  }

  @Override
  public void require(Permission permission) {
    Objects.requireNonNull(permission, "permission");
    String subject =
        currentSubject
            .currentSubject()
            .orElseThrow(() -> new AccessDeniedException("Aucun utilisateur authentifié"));
    UserAccount account =
        accounts
            .findBySubject(subject)
            .orElseThrow(
                () -> new AccessDeniedException("Aucun compte actif pour le sujet authentifié"));
    if (!account.isActive()) {
      throw new AccessDeniedException("Compte désactivé");
    }
    Map<Profile, Set<Permission>> matrix = permissions.findPermissionsByProfile(account.profiles());
    Set<Permission> effective = account.effectivePermissions(matrix);
    if (!effective.contains(permission)) {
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
