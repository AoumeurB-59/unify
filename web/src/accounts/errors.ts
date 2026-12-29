import { AccountApiError } from '../api/accounts';
import { PersonApiError } from '../api/persons';
import type { TranslationKey } from '../i18n/translations';

export type AccountLoadErrorReason = 'accessDenied' | 'sessionExpired' | 'absent' | 'retryable';

export function classifyAccountLoadError(error: unknown): AccountLoadErrorReason {
  if (!(error instanceof AccountApiError)) {
    return 'retryable';
  }
  if (error.status === 401) {
    return 'sessionExpired';
  }
  if (error.status === 403 || error.code === 'ACCESS_DENIED') {
    return 'accessDenied';
  }
  if (error.status === 404 || error.code === 'ACCOUNT_NOT_FOUND') {
    return 'absent';
  }
  return 'retryable';
}

export function accountLoadErrorKey(
  reason: Exclude<AccountLoadErrorReason, 'absent'>,
): TranslationKey {
  switch (reason) {
    case 'accessDenied':
      return 'accounts.error.accessDenied';
    case 'sessionExpired':
      return 'auth.sessionExpired';
    case 'retryable':
      return 'accounts.error.load';
  }
}

const MUTATION_ERROR_KEYS: Record<string, TranslationKey> = {
  ACCOUNT_ALREADY_EXISTS_FOR_PERSON: 'accounts.error.accountAlreadyExists',
  ACCOUNT_CONFLICT: 'accounts.error.accountConflict',
  INVITATION_ALREADY_ACCEPTED: 'accounts.error.invitationAlreadyAccepted',
  PROFILE_ALREADY_ASSIGNED: 'accounts.error.profileAlreadyAssigned',
  PROFILE_NOT_ASSIGNED: 'accounts.error.profileNotAssigned',
  PROFILE_NOT_FOUND: 'accounts.error.profileNotFound',
  SELF_SERVICE_PROFILE_REQUIRED: 'accounts.error.selfServiceProfileRequired',
  ACCOUNT_ALREADY_DISABLED: 'accounts.error.accountAlreadyDisabled',
  ACCOUNT_ALREADY_ACTIVE: 'accounts.error.accountAlreadyActive',
  ACCOUNT_NOT_FOUND: 'accounts.error.accountNotFound',
  PERSON_NOT_FOUND: 'accounts.error.personNotFound',
  IDENTITY_PROVIDER_UNAVAILABLE: 'accounts.error.identityProviderUnavailable',
  INVALID_REQUEST: 'accounts.error.invalidRequest',
};

function mapValidationError(error: AccountApiError): TranslationKey {
  const invalidProfile = error.details.some(
    (detail) =>
      detail.code === 'INVALID_PROFILE' ||
      (detail.field === 'profile' && detail.code === 'REQUIRED'),
  );
  if (invalidProfile) {
    return 'accounts.error.invalidProfile';
  }
  if (error.details.some((detail) => detail.field === 'profiles' && detail.code === 'REQUIRED')) {
    return 'accounts.error.profilesRequired';
  }
  return 'accounts.error.actionFailed';
}

export function mapAccountMutationError(error: unknown): TranslationKey {
  if (!(error instanceof AccountApiError)) {
    return 'accounts.error.actionFailed';
  }
  if (error.status === 401) {
    return 'auth.sessionExpired';
  }
  if (error.status === 403 || error.code === 'ACCESS_DENIED') {
    return 'accounts.error.accessDenied';
  }
  if (error.code === 'VALIDATION_ERROR') {
    return mapValidationError(error);
  }
  if (error.code !== null) {
    const key = MUTATION_ERROR_KEYS[error.code];
    if (key !== undefined) {
      return key;
    }
  }
  if (error.status === 404) {
    return 'accounts.error.accountNotFound';
  }
  return 'accounts.error.actionFailed';
}

export function mapAnonymizeError(error: unknown): TranslationKey {
  if (!(error instanceof PersonApiError)) {
    return 'accounts.error.anonymizeFailed';
  }
  if (error.status === 401) {
    return 'auth.sessionExpired';
  }
  if (error.status === 403 || error.code === 'ACCESS_DENIED') {
    return 'accounts.error.accessDenied';
  }
  if (error.status === 404 || error.code === 'PERSON_NOT_FOUND') {
    return 'accounts.error.personNotFound';
  }
  if (error.code === 'IDENTITY_PROVIDER_UNAVAILABLE') {
    return 'accounts.error.identityProviderUnavailable';
  }
  if (error.code === 'INVALID_REQUEST') {
    return 'accounts.error.invalidRequest';
  }
  return 'accounts.error.anonymizeFailed';
}
