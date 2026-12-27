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

export type DesignSystemActionErrorReason =
  | 'accessDenied'
  | 'sessionExpired'
  | 'themeNotFound'
  | 'themeBuiltIn'
  | 'themeDefault'
  | 'retryable';

export type DesignSystemActionKind = 'delete' | 'setDefault';

export function classifyDesignSystemActionError(error: unknown): DesignSystemActionErrorReason {
  if (error instanceof DesignSystemApiError) {
    if (error.status === 401) {
      return 'sessionExpired';
    }
    if (error.status === 403 || error.code === 'ACCESS_DENIED') {
      return 'accessDenied';
    }
    if (error.status === 404 || error.code === 'DESIGN_SYSTEM_THEME_NOT_FOUND') {
      return 'themeNotFound';
    }
    if (error.code === 'THEME_BUILT_IN') {
      return 'themeBuiltIn';
    }
    if (error.code === 'THEME_DEFAULT') {
      return 'themeDefault';
    }
  }
  return 'retryable';
}

export function designSystemActionErrorKey(
  reason: DesignSystemActionErrorReason,
  action: DesignSystemActionKind,
): TranslationKey {
  switch (reason) {
    case 'accessDenied':
      return 'designSystem.error.accessDenied';
    case 'sessionExpired':
      return 'auth.sessionExpired';
    case 'themeNotFound':
      return 'designSystem.error.themeNotFound';
    case 'themeBuiltIn':
      return 'designSystem.error.themeBuiltIn';
    case 'themeDefault':
      return 'designSystem.error.themeDefault';
    case 'retryable':
      return action === 'delete' ? 'designSystem.error.delete' : 'designSystem.error.setDefault';
  }
}
