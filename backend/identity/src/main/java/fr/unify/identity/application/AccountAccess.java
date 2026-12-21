package fr.unify.identity.application;

import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import java.util.Objects;

/**
 * Règles transverses de résolution du Compte utilisateur actif de l'utilisateur authentifié :
 * chaque refus significatif est consigné dans le journal d'audit dans une transaction indépendante
 * afin de survivre au rollback éventuel de la transaction appelante.
 */
final class AccountAccess {

  private AccountAccess() {}

  static String requireSubject(CurrentSubjectPort currentSubject, AuditLogRecorder auditLog) {
    Objects.requireNonNull(currentSubject, "currentSubject");
    Objects.requireNonNull(auditLog, "auditLog");
    String subject = currentSubject.currentSubject().orElse(null);
    if (subject == null) {
      auditLog.recordAccessDenied(AccessDeniedEvents.unauthenticated());
      throw new AccessDeniedException("Aucun utilisateur authentifié");
    }
    return subject;
  }

  static UserAccount requireActive(String subject, UserAccount account, AuditLogRecorder auditLog) {
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(auditLog, "auditLog");
    if (!account.isActive()) {
      auditLog.recordAccessDenied(AccessDeniedEvents.accountDisabled(subject, account.personId()));
      throw new AccessDeniedException("Compte désactivé");
    }
    return account;
  }
}
