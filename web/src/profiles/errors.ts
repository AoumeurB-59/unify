import { ProfileApiError } from '../api/profile';
import type { TranslationKey } from '../i18n/translations';

export type ProfileLoadErrorReason = 'accessDenied' | 'sessionExpired' | 'retryable';

export type ProfileFieldName =
  'nameFr' | 'nameAr' | 'nameEn' | 'descriptionFr' | 'descriptionAr' | 'descriptionEn' | 'color';

export type ProfileFieldErrors = Partial<Record<ProfileFieldName, TranslationKey>>;

export const PROFILE_FIELD_NAMES: readonly ProfileFieldName[] = [
  'nameFr',
  'nameAr',
  'nameEn',
  'descriptionFr',
  'descriptionAr',
  'descriptionEn',
  'color',
];

export function classifyProfileLoadError(error: unknown): ProfileLoadErrorReason {
  if (!(error instanceof ProfileApiError)) {
    return 'retryable';
  }
  if (error.status === 401) {
    return 'sessionExpired';
  }
  if (error.status === 403 || error.code === 'ACCESS_DENIED') {
    return 'accessDenied';
  }
  return 'retryable';
}

export function profileLoadErrorKey(reason: ProfileLoadErrorReason): TranslationKey {
  switch (reason) {
    case 'accessDenied':
      return 'profiles.error.accessDenied';
    case 'sessionExpired':
      return 'auth.sessionExpired';
    case 'retryable':
      return 'profiles.error.load';
  }
}

export function profileValidationCodeKey(code: string): TranslationKey {
  switch (code) {
    case 'REQUIRED':
      return 'profiles.validation.required';
    case 'TOO_LONG':
      return 'profiles.validation.tooLong';
    case 'INVALID_COLOR':
      return 'profiles.validation.invalidColor';
    case 'NAME_ALREADY_EXISTS':
      return 'profiles.validation.nameAlreadyExists';
    default:
      return 'profiles.validation.invalid';
  }
}

function isProfileFieldName(field: string): field is ProfileFieldName {
  return (PROFILE_FIELD_NAMES as readonly string[]).includes(field);
}

export function profileFieldErrors(error: ProfileApiError): ProfileFieldErrors {
  const errors: ProfileFieldErrors = {};
  for (const detail of error.details) {
    if (isProfileFieldName(detail.field)) {
      errors[detail.field] = profileValidationCodeKey(detail.code);
    }
  }
  return errors;
}

const MUTATION_ERROR_KEYS: Record<string, TranslationKey> = {
  PROFILE_NOT_FOUND: 'profiles.error.notFound',
  PROFILE_IMMUTABLE: 'profiles.error.immutable',
  PROFILE_UNDELETABLE: 'profiles.error.undeletable',
  PROFILE_ASSIGNED: 'profiles.error.assigned',
};

export function mapProfileMutationError(error: unknown): TranslationKey {
  if (!(error instanceof ProfileApiError)) {
    return 'profiles.error.actionFailed';
  }
  if (error.status === 401) {
    return 'auth.sessionExpired';
  }
  if (error.status === 403 || error.code === 'ACCESS_DENIED') {
    return 'profiles.error.accessDenied';
  }
  if (error.code === 'VALIDATION_ERROR') {
    return 'profiles.error.validation';
  }
  if (error.code !== null) {
    const key = MUTATION_ERROR_KEYS[error.code];
    if (key !== undefined) {
      return key;
    }
  }
  if (error.status === 404) {
    return 'profiles.error.notFound';
  }
  return 'profiles.error.actionFailed';
}
