import { DesignSystemApiError } from '../api/designSystem';
import type { TranslationKey } from '../i18n/translations';

export type DesignSystemLoadErrorReason = 'accessDenied' | 'sessionExpired' | 'retryable';

export type DesignSystemImportErrorReason =
  'accessDenied' | 'sessionExpired' | 'duplicateLabel' | 'validation' | 'retryable';

export function classifyDesignSystemLoadError(error: unknown): DesignSystemLoadErrorReason {
  if (error instanceof DesignSystemApiError) {
    if (error.status === 401) {
      return 'sessionExpired';
    }
    if (error.status === 403 || error.code === 'ACCESS_DENIED') {
      return 'accessDenied';
    }
  }
  return 'retryable';
}

export function designSystemLoadErrorKey(reason: DesignSystemLoadErrorReason): TranslationKey {
  switch (reason) {
    case 'accessDenied':
      return 'designSystem.error.accessDenied';
    case 'sessionExpired':
      return 'auth.sessionExpired';
    case 'retryable':
      return 'designSystem.error.load';
  }
}

export function classifyDesignSystemImportError(error: unknown): DesignSystemImportErrorReason {
  if (error instanceof DesignSystemApiError) {
    if (error.status === 401) {
      return 'sessionExpired';
    }
    if (error.status === 403 || error.code === 'ACCESS_DENIED') {
      return 'accessDenied';
    }
    if (error.status === 409 || error.code === 'THEME_LABEL_ALREADY_EXISTS') {
      return 'duplicateLabel';
    }
    if (
      error.status === 400 ||
      error.code === 'VALIDATION_ERROR' ||
      error.code === 'INVALID_REQUEST'
    ) {
      return 'validation';
    }
  }
  return 'retryable';
}

export function designSystemImportErrorKey(reason: DesignSystemImportErrorReason): TranslationKey {
  switch (reason) {
    case 'accessDenied':
      return 'designSystem.error.accessDenied';
    case 'sessionExpired':
      return 'auth.sessionExpired';
    case 'duplicateLabel':
      return 'designSystem.error.duplicate';
    case 'validation':
      return 'designSystem.error.validation';
    case 'retryable':
      return 'designSystem.error.import';
  }
}
