import { AuditApiError } from '../api/audit';
import { LoginHistoryApiError } from '../api/loginHistory';
import type { TranslationKey } from '../i18n/translations';

export type AuditErrorReason =
  'accessDenied' | 'sessionExpired' | 'invalidPeriod' | 'invalidRequest' | 'retryable';

export function classifyAuditError(error: unknown): AuditErrorReason {
  if (error instanceof AuditApiError) {
    if (error.status === 401) {
      return 'sessionExpired';
    }
    if (error.status === 403 || error.code === 'ACCESS_DENIED') {
      return 'accessDenied';
    }
    if (error.details.some((detail) => detail.code === 'INVALID_PERIOD')) {
      return 'invalidPeriod';
    }
    if (
      error.status === 400 ||
      error.code === 'VALIDATION_ERROR' ||
      error.code === 'INVALID_REQUEST'
    ) {
      return 'invalidRequest';
    }
  }
  return 'retryable';
}

export function auditErrorKey(reason: AuditErrorReason): TranslationKey {
  switch (reason) {
    case 'accessDenied':
      return 'audit.error.accessDenied';
    case 'sessionExpired':
      return 'auth.sessionExpired';
    case 'invalidPeriod':
      return 'audit.error.invalidPeriod';
    case 'invalidRequest':
      return 'audit.error.invalidRequest';
    case 'retryable':
      return 'audit.error.load';
  }
}

export type LoginHistoryErrorReason = 'sessionExpired' | 'inactive' | 'retryable';

export function classifyLoginHistoryError(error: unknown): LoginHistoryErrorReason {
  if (error instanceof LoginHistoryApiError) {
    if (error.status === 401) {
      return 'sessionExpired';
    }
    if (
      error.status === 403 ||
      error.status === 404 ||
      error.code === 'ACCOUNT_NOT_FOUND' ||
      error.code === 'ACCESS_DENIED'
    ) {
      return 'inactive';
    }
  }
  return 'retryable';
}

export function loginHistoryErrorKey(reason: LoginHistoryErrorReason): TranslationKey {
  switch (reason) {
    case 'sessionExpired':
      return 'auth.sessionExpired';
    case 'inactive':
      return 'profile.accountInactive';
    case 'retryable':
      return 'loginHistory.error.load';
  }
}
