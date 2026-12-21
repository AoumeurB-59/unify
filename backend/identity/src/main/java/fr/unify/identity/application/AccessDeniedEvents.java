package fr.unify.identity.application;

import fr.unify.identity.domain.AuditActors;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.shared.domain.Permission;
import java.util.Map;
import java.util.UUID;

/** Fabrique les événements d'audit des refus d'accès significatifs (ADR 0030). */
final class AccessDeniedEvents {

  static final String REASON = "reason";
  static final String PERMISSION = "permission";
  static final String UNAUTHENTICATED = "UNAUTHENTICATED";
  static final String NO_ACCOUNT = "NO_ACCOUNT";
  static final String ACCOUNT_DISABLED = "ACCOUNT_DISABLED";
  static final String MISSING_PERMISSION = "MISSING_PERMISSION";

  private AccessDeniedEvents() {}

  static AuditEvent unauthenticated() {
    return new AuditEvent(
        AuditActors.ANONYMOUS, AuditEventType.ACCESS_DENIED, null, Map.of(REASON, UNAUTHENTICATED));
  }

  static AuditEvent noAccount(String subject) {
    return new AuditEvent(subject, AuditEventType.ACCESS_DENIED, null, Map.of(REASON, NO_ACCOUNT));
  }

  static AuditEvent accountDisabled(String subject, UUID personId) {
    return new AuditEvent(
        subject, AuditEventType.ACCESS_DENIED, personId, Map.of(REASON, ACCOUNT_DISABLED));
  }

  static AuditEvent missingPermission(String subject, UUID personId, Permission permission) {
    String permissionLabel =
        permission.module() + "/" + permission.feature() + "/" + permission.action();
    return new AuditEvent(
        subject,
        AuditEventType.ACCESS_DENIED,
        personId,
        Map.of(REASON, MISSING_PERMISSION, PERMISSION, permissionLabel));
  }
}
