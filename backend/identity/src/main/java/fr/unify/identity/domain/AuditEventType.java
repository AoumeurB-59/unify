package fr.unify.identity.domain;

/** Types d'événements sensibles consignés dans le journal d'audit (ADR 0030). */
public enum AuditEventType {
  FIRST_ADMINISTRATOR_BOOTSTRAPPED,
  ACCESS_DENIED,
  PERMISSION_MATRIX_UPDATED,
  INVITATION_SENT,
  INVITATION_RESENT,
  INVITATION_ACCEPTED
}
