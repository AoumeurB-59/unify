package fr.unify.identity.domain;

/** Types d'événements sensibles consignés dans le journal d'audit (ADR 0030, ADR 0034). */
public enum AuditEventType {
  FIRST_ADMINISTRATOR_BOOTSTRAPPED,
  ACCESS_DENIED,
  PERMISSION_MATRIX_UPDATED,
  INVITATION_SENT,
  INVITATION_RESENT,
  INVITATION_ACCEPTED,
  ACCOUNT_CREATED,
  ACCOUNT_PROFILES_CHANGED,
  ACCOUNT_DISABLED,
  ACCOUNT_REACTIVATED,
  ACCOUNT_SESSIONS_REVOKED,
  ACCOUNT_DELETED,
  PERSON_ANONYMIZED,
  PERSON_UPDATED,
  PERSON_EMAIL_CHANGE_REQUESTED,
  PERSON_EMAIL_CHANGE_CANCELLED,
  LOGIN_SUCCEEDED,
  LOGIN_FAILED,
  MFA_ENABLED,
  MFA_DISABLED,
  RECOVERY_CODE_USED,
  PASSWORD_RESET,
  DESIGN_SYSTEM_THEME_IMPORTED,
  DESIGN_SYSTEM_THEME_DELETED,
  DESIGN_SYSTEM_DEFAULT_THEME_CHANGED;

  /** Indique si le type provient du flux entrant des événements d'authentification Keycloak. */
  public boolean isAuthenticationEvent() {
    return switch (this) {
      case LOGIN_SUCCEEDED,
          LOGIN_FAILED,
          MFA_ENABLED,
          MFA_DISABLED,
          RECOVERY_CODE_USED,
          PASSWORD_RESET ->
          true;
      default -> false;
    };
  }
}
