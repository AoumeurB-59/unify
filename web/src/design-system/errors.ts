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

export type DesignSystemFontActionKind = 'import' | 'delete';

export type DesignSystemFontErrorReason =
  | 'accessDenied'
  | 'sessionExpired'
  | 'validation'
  | 'fontNotFound'
  | 'fontBuiltIn'
  | 'fontInUse'
  | 'fontKeyExists'
  | 'fontLabelExists'
  | 'conflict'
  | 'retryable';

const FONT_CONFLICT_REASONS: Record<string, DesignSystemFontErrorReason> = {
  FONT_BUILT_IN: 'fontBuiltIn',
  FONT_IN_USE: 'fontInUse',
  FONT_KEY_ALREADY_EXISTS: 'fontKeyExists',
  FONT_LABEL_ALREADY_EXISTS: 'fontLabelExists',
};

const FONT_ERROR_KEYS: Record<Exclude<DesignSystemFontErrorReason, 'retryable'>, TranslationKey> = {
  accessDenied: 'designSystem.error.fontAccessDenied',
  sessionExpired: 'auth.sessionExpired',
  validation: 'designSystem.error.fontValidation',
  fontNotFound: 'designSystem.error.fontNotFound',
  fontBuiltIn: 'designSystem.error.fontBuiltIn',
  fontInUse: 'designSystem.error.fontInUse',
  fontKeyExists: 'designSystem.error.fontKeyExists',
  fontLabelExists: 'designSystem.error.fontLabelExists',
  conflict: 'designSystem.error.fontConflict',
};

const FONT_FIELD_ERROR_KEYS: Record<string, TranslationKey> = {
  'key:REQUIRED': 'designSystem.fontKeyRequired',
  'key:TOO_LONG': 'designSystem.fontKeyTooLong',
  'key:INVALID_FONT_KEY': 'designSystem.fontKeyInvalid',
  'label:REQUIRED': 'designSystem.fontLabelRequired',
  'label:TOO_LONG': 'designSystem.fontLabelTooLong',
  'category:REQUIRED': 'designSystem.fontCategoryRequired',
  'category:INVALID_CATEGORY': 'designSystem.fontCategoryInvalid',
  'file:REQUIRED': 'designSystem.fontFileRequired',
  'file:INVALID_FONT_FILE': 'designSystem.fontFileInvalid',
  'file:FILE_TOO_LARGE': 'designSystem.fontFileTooLarge',
};

function isFontAccessDenied(error: DesignSystemApiError): boolean {
  return error.status === 403 || error.code === 'ACCESS_DENIED';
}

function isFontValidationError(error: DesignSystemApiError): boolean {
  return (
    error.status === 400 || error.code === 'VALIDATION_ERROR' || error.code === 'INVALID_REQUEST'
  );
}

function isFontNotFound(error: DesignSystemApiError): boolean {
  return error.status === 404 || error.code === 'FONT_NOT_FOUND';
}

function fontConflictReason(code: string | null): DesignSystemFontErrorReason | null {
  if (code === null || !Object.hasOwn(FONT_CONFLICT_REASONS, code)) {
    return null;
  }
  return FONT_CONFLICT_REASONS[code] ?? null;
}

export function classifyDesignSystemFontError(error: unknown): DesignSystemFontErrorReason {
  if (!(error instanceof DesignSystemApiError)) {
    return 'retryable';
  }
  if (error.status === 401) {
    return 'sessionExpired';
  }
  if (isFontAccessDenied(error)) {
    return 'accessDenied';
  }
  if (isFontNotFound(error)) {
    return 'fontNotFound';
  }
  const conflict = fontConflictReason(error.code);
  if (conflict !== null) {
    return conflict;
  }
  if (isFontValidationError(error)) {
    return 'validation';
  }
  return error.status === 409 ? 'conflict' : 'retryable';
}

export function designSystemFontErrorKey(
  reason: DesignSystemFontErrorReason,
  action: DesignSystemFontActionKind,
): TranslationKey {
  if (reason === 'retryable') {
    return action === 'delete' ? 'designSystem.error.fontDelete' : 'designSystem.error.fontImport';
  }
  return FONT_ERROR_KEYS[reason];
}

export function designSystemFontFieldErrorKey(field: string, code: string): TranslationKey | null {
  const key = `${field}:${code}`;
  return Object.hasOwn(FONT_FIELD_ERROR_KEYS, key) ? (FONT_FIELD_ERROR_KEYS[key] ?? null) : null;
}
