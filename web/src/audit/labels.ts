import type { AuditEventType } from '../api/audit';
import type { Translate, TranslationKey } from '../i18n/translations';

const EVENT_LABEL_KEYS: Record<AuditEventType, TranslationKey> = {
  FIRST_ADMINISTRATOR_BOOTSTRAPPED: 'audit.event.FIRST_ADMINISTRATOR_BOOTSTRAPPED',
  ACCESS_DENIED: 'audit.event.ACCESS_DENIED',
  PERMISSION_MATRIX_UPDATED: 'audit.event.PERMISSION_MATRIX_UPDATED',
  INVITATION_SENT: 'audit.event.INVITATION_SENT',
  INVITATION_RESENT: 'audit.event.INVITATION_RESENT',
  INVITATION_ACCEPTED: 'audit.event.INVITATION_ACCEPTED',
  ACCOUNT_CREATED: 'audit.event.ACCOUNT_CREATED',
  ACCOUNT_PROFILES_CHANGED: 'audit.event.ACCOUNT_PROFILES_CHANGED',
  ACCOUNT_DISABLED: 'audit.event.ACCOUNT_DISABLED',
  ACCOUNT_REACTIVATED: 'audit.event.ACCOUNT_REACTIVATED',
  ACCOUNT_SESSIONS_REVOKED: 'audit.event.ACCOUNT_SESSIONS_REVOKED',
  ACCOUNT_DELETED: 'audit.event.ACCOUNT_DELETED',
  PERSON_ANONYMIZED: 'audit.event.PERSON_ANONYMIZED',
  PERSON_UPDATED: 'audit.event.PERSON_UPDATED',
  LOGIN_SUCCEEDED: 'audit.event.LOGIN_SUCCEEDED',
  LOGIN_FAILED: 'audit.event.LOGIN_FAILED',
  MFA_ENABLED: 'audit.event.MFA_ENABLED',
  MFA_DISABLED: 'audit.event.MFA_DISABLED',
  RECOVERY_CODE_USED: 'audit.event.RECOVERY_CODE_USED',
  PASSWORD_RESET: 'audit.event.PASSWORD_RESET',
};

export function auditEventLabel(t: Translate, eventType: AuditEventType): string {
  return t(EVENT_LABEL_KEYS[eventType]);
}
