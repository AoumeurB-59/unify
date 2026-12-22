import { PermissionMatrixApiError } from '../api/permissions';
import type { TranslationKey } from '../i18n/translations';

export type PermissionLoadErrorReason = 'accessDenied' | 'sessionExpired' | 'retryable';

export type PermissionErrorScope = 'load' | 'history';

export function classifyPermissionLoadError(error: unknown): PermissionLoadErrorReason {
  if (error instanceof PermissionMatrixApiError) {
    if (error.status === 401) {
      return 'sessionExpired';
    }
    if (error.status === 403 || error.code === 'ACCESS_DENIED') {
      return 'accessDenied';
    }
  }
  return 'retryable';
}

export function permissionErrorKey(
  reason: PermissionLoadErrorReason,
  scope: PermissionErrorScope = 'load',
): TranslationKey {
  switch (reason) {
    case 'accessDenied':
      return 'permissions.error.accessDenied';
    case 'sessionExpired':
      return 'auth.sessionExpired';
    case 'retryable':
      return scope === 'history' ? 'permissions.historyError' : 'permissions.error.load';
  }
}

function hasUnknownPermissionDetail(error: PermissionMatrixApiError): boolean {
  return error.details.some((detail) => detail.code === 'UNKNOWN_PERMISSION');
}

function conflictErrorKey(code: string | null): TranslationKey | null {
  switch (code) {
    case 'PROTECTED_PERMISSION':
      return 'permissions.error.protected';
    case 'PERMISSION_ALREADY_GRANTED':
      return 'permissions.error.alreadyGranted';
    case 'PERMISSION_NOT_GRANTED':
      return 'permissions.error.notGranted';
    default:
      return null;
  }
}

function mapHttpMutationError(error: PermissionMatrixApiError): TranslationKey {
  if (error.status === 401) {
    return 'auth.sessionExpired';
  }
  if (error.status === 403 || error.code === 'ACCESS_DENIED') {
    return 'permissions.error.accessDenied';
  }
  const conflictKey = conflictErrorKey(error.code);
  if (conflictKey !== null) {
    return conflictKey;
  }
  if (hasUnknownPermissionDetail(error)) {
    return 'permissions.error.unknown';
  }
  if (error.code === 'VALIDATION_ERROR' || error.code === 'INVALID_REQUEST') {
    return 'permissions.error.invalidRequest';
  }
  return 'permissions.error.update';
}

export function mapPermissionMutationError(error: unknown): TranslationKey {
  if (!(error instanceof PermissionMatrixApiError)) {
    return 'permissions.error.update';
  }
  return mapHttpMutationError(error);
}
