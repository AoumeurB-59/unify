import { PersonApiError, type PersonFieldErrorDetail } from '../api/persons';
import { ProfileApiError } from '../api/profile';
import type { TranslationKey } from '../i18n/translations';
import type {
  EmailChangeField,
  EmailChangeFormErrors,
  PersonField,
  PersonFormErrorCode,
  PersonFormErrors,
  ProfileEditableField,
  ProfileFormErrors,
} from './validation';

export type PersonLoadErrorReason = 'accessDenied' | 'sessionExpired' | 'notFound' | 'retryable';

export type PersonLoadErrorScope = 'list' | 'detail';

export interface PersonLoadErrorOptions {
  invalidRequestAsNotFound?: boolean;
}

export function classifyPersonLoadError(
  error: unknown,
  options: PersonLoadErrorOptions = {},
): PersonLoadErrorReason {
  if (error instanceof PersonApiError) {
    if (error.status === 401) {
      return 'sessionExpired';
    }
    if (error.status === 403 || error.code === 'ACCESS_DENIED') {
      return 'accessDenied';
    }
    if (error.status === 404 || error.code === 'PERSON_NOT_FOUND') {
      return 'notFound';
    }
    if (options.invalidRequestAsNotFound === true && error.code === 'INVALID_REQUEST') {
      return 'notFound';
    }
  }
  return 'retryable';
}

export function personLoadErrorKey(
  reason: PersonLoadErrorReason,
  scope: PersonLoadErrorScope,
): TranslationKey {
  switch (reason) {
    case 'accessDenied':
      return 'persons.error.accessDenied';
    case 'sessionExpired':
      return 'auth.sessionExpired';
    case 'notFound':
      return scope === 'list' ? 'persons.error.loadList' : 'persons.error.notFound';
    case 'retryable':
      return scope === 'list' ? 'persons.error.loadList' : 'persons.error.loadDetail';
  }
}

export interface CreatePersonErrorMapping {
  fieldErrors: PersonFormErrors;
  generalError: TranslationKey | null;
}

const FIELD_BY_NAME: Record<string, PersonField> = {
  lastName: 'lastName',
  firstName: 'firstName',
  birthDate: 'birthDate',
  email: 'email',
  phone: 'phone',
};

const DETAIL_CODE_BY_NAME: Record<string, PersonFormErrorCode> = {
  REQUIRED: 'REQUIRED',
  TOO_LONG: 'TOO_LONG',
  INVALID_EMAIL: 'INVALID_EMAIL',
  INVALID_PHONE: 'INVALID_PHONE',
  INVALID_BIRTH_DATE: 'INVALID_BIRTH_DATE',
};

function mapFieldDetails<F extends string>(
  details: PersonFieldErrorDetail[],
  fieldsByName: Record<string, F>,
): Partial<Record<F, PersonFormErrorCode>> {
  const fieldErrors: Partial<Record<F, PersonFormErrorCode>> = {};
  for (const detail of details) {
    const field = fieldsByName[detail.field];
    if (field === undefined || fieldErrors[field] !== undefined) {
      continue;
    }
    fieldErrors[field] = DETAIL_CODE_BY_NAME[detail.code] ?? 'INVALID';
  }
  return fieldErrors;
}

export function mapCreatePersonError(error: unknown): CreatePersonErrorMapping {
  if (error instanceof PersonApiError) {
    if (error.status === 409 || error.code === 'PERSON_EMAIL_ALREADY_EXISTS') {
      return { fieldErrors: { email: 'EMAIL_ALREADY_EXISTS' }, generalError: null };
    }
    if (error.status === 403 || error.code === 'ACCESS_DENIED') {
      return { fieldErrors: {}, generalError: 'persons.error.accessDenied' };
    }
    if (error.status === 401) {
      return { fieldErrors: {}, generalError: 'auth.sessionExpired' };
    }
    if (error.code === 'VALIDATION_ERROR') {
      const fieldErrors = mapFieldDetails(error.details, FIELD_BY_NAME);
      return {
        fieldErrors,
        generalError: Object.keys(fieldErrors).length === 0 ? 'persons.error.validation' : null,
      };
    }
    if (error.code === 'INVALID_REQUEST') {
      return { fieldErrors: {}, generalError: 'persons.error.invalidRequest' };
    }
  }
  return { fieldErrors: {}, generalError: 'persons.error.create' };
}

export interface UpdateProfileErrorMapping {
  fieldErrors: ProfileFormErrors;
  generalError: TranslationKey | null;
}

export interface UpdatePersonErrorMapping {
  fieldErrors: ProfileFormErrors;
  generalError: TranslationKey | null;
}

const EDITABLE_PERSON_FIELD_BY_NAME: Record<string, ProfileEditableField> = {
  lastName: 'lastName',
  firstName: 'firstName',
  birthDate: 'birthDate',
  phone: 'phone',
};

interface EditablePersonErrorKeys {
  fallback: TranslationKey;
  validation: TranslationKey;
  anonymized: TranslationKey;
  accessDenied: TranslationKey;
  notFound: TranslationKey;
  invalidRequest: TranslationKey;
}

interface EditablePersonApiError {
  status: number | null;
  code: string | null;
  details: PersonFieldErrorDetail[];
}

function isEditablePersonApiError(error: unknown): error is EditablePersonApiError {
  return error instanceof PersonApiError || error instanceof ProfileApiError;
}

function editableErrorKeyByCode(
  code: string | null,
  keys: EditablePersonErrorKeys,
): TranslationKey | null {
  switch (code) {
    case 'PERSON_ANONYMIZED':
      return keys.anonymized;
    case 'ACCESS_DENIED':
      return keys.accessDenied;
    case 'PERSON_NOT_FOUND':
    case 'ACCOUNT_NOT_FOUND':
      return keys.notFound;
    case 'INVALID_REQUEST':
      return keys.invalidRequest;
    default:
      return null;
  }
}

function editableErrorKeyByStatus(
  status: number | null,
  keys: EditablePersonErrorKeys,
): TranslationKey | null {
  switch (status) {
    case 401:
      return 'auth.sessionExpired';
    case 403:
      return keys.accessDenied;
    case 404:
      return keys.notFound;
    case 409:
      return keys.anonymized;
    default:
      return null;
  }
}

function mapEditablePersonError(
  error: unknown,
  keys: EditablePersonErrorKeys,
): UpdateProfileErrorMapping {
  if (!isEditablePersonApiError(error)) {
    return { fieldErrors: {}, generalError: keys.fallback };
  }
  if (error.code === 'VALIDATION_ERROR') {
    const fieldErrors = mapFieldDetails(error.details, EDITABLE_PERSON_FIELD_BY_NAME);
    return {
      fieldErrors,
      generalError: Object.keys(fieldErrors).length === 0 ? keys.validation : null,
    };
  }
  const generalError =
    editableErrorKeyByCode(error.code, keys) ??
    editableErrorKeyByStatus(error.status, keys) ??
    keys.fallback;
  return { fieldErrors: {}, generalError };
}

const PROFILE_ERROR_KEYS: EditablePersonErrorKeys = {
  fallback: 'profile.error.update',
  validation: 'profile.error.validation',
  anonymized: 'profile.error.anonymized',
  accessDenied: 'profile.error.accessDenied',
  notFound: 'profile.accountInactive',
  invalidRequest: 'profile.error.invalidRequest',
};

const PERSON_UPDATE_ERROR_KEYS: EditablePersonErrorKeys = {
  fallback: 'persons.error.update',
  validation: 'persons.error.validation',
  anonymized: 'persons.error.anonymized',
  accessDenied: 'persons.error.accessDenied',
  notFound: 'persons.error.notFound',
  invalidRequest: 'persons.error.invalidRequest',
};

export function mapUpdateProfileError(error: unknown): UpdateProfileErrorMapping {
  return mapEditablePersonError(error, PROFILE_ERROR_KEYS);
}

export function mapUpdatePersonError(error: unknown): UpdatePersonErrorMapping {
  return mapEditablePersonError(error, PERSON_UPDATE_ERROR_KEYS);
}

export interface EmailChangeErrorMapping {
  fieldErrors: EmailChangeFormErrors;
  generalError: TranslationKey | null;
}

const EMAIL_CHANGE_FIELD_BY_NAME: Record<string, EmailChangeField> = {
  email: 'email',
};

const EMAIL_CHANGE_CODE_ERROR_KEYS: Record<string, TranslationKey> = {
  PERSON_ANONYMIZED: 'profile.error.anonymized',
  ACCESS_DENIED: 'profile.error.accessDenied',
  ACCOUNT_NOT_FOUND: 'profile.accountInactive',
  INVALID_REQUEST: 'profile.error.invalidRequest',
  IDENTITY_PROVIDER_UNAVAILABLE: 'profile.email.error.providerUnavailable',
};

const EMAIL_CHANGE_STATUS_ERROR_KEYS: Record<number, TranslationKey> = {
  401: 'auth.sessionExpired',
  403: 'profile.error.accessDenied',
  404: 'profile.accountInactive',
  503: 'profile.email.error.providerUnavailable',
};

export function mapEmailChangeError(error: unknown): EmailChangeErrorMapping {
  if (!(error instanceof ProfileApiError)) {
    return { fieldErrors: {}, generalError: 'profile.email.error.request' };
  }
  if (error.code === 'VALIDATION_ERROR') {
    const fieldErrors = mapFieldDetails(error.details, EMAIL_CHANGE_FIELD_BY_NAME);
    return {
      fieldErrors,
      generalError: Object.keys(fieldErrors).length === 0 ? 'profile.error.validation' : null,
    };
  }
  if (error.code === 'PERSON_EMAIL_ALREADY_EXISTS') {
    return { fieldErrors: { email: 'EMAIL_ALREADY_EXISTS' }, generalError: null };
  }
  const generalError =
    (error.code === null ? undefined : EMAIL_CHANGE_CODE_ERROR_KEYS[error.code]) ??
    (error.status === null ? undefined : EMAIL_CHANGE_STATUS_ERROR_KEYS[error.status]) ??
    'profile.email.error.request';
  return { fieldErrors: {}, generalError };
}

export function mapCancelEmailChangeError(error: unknown): TranslationKey {
  if (error instanceof ProfileApiError) {
    if (error.status === 401) {
      return 'auth.sessionExpired';
    }
    if (error.status === 403 || error.code === 'ACCESS_DENIED') {
      return 'profile.error.accessDenied';
    }
    if (error.status === 404 || error.code === 'ACCOUNT_NOT_FOUND') {
      return 'profile.accountInactive';
    }
  }
  return 'profile.email.error.cancel';
}

export interface PersonEmailChangeErrorMapping {
  fieldErrors: EmailChangeFormErrors;
  generalError: TranslationKey | null;
}

const PERSON_EMAIL_CHANGE_CODE_ERROR_KEYS: Record<string, TranslationKey> = {
  PERSON_ANONYMIZED: 'persons.error.anonymized',
  ACCESS_DENIED: 'persons.error.accessDenied',
  PERSON_NOT_FOUND: 'persons.error.notFound',
  ACCOUNT_NOT_FOUND: 'persons.error.notFound',
  INVALID_REQUEST: 'persons.error.invalidRequest',
  IDENTITY_PROVIDER_UNAVAILABLE: 'persons.email.error.providerUnavailable',
};

const PERSON_EMAIL_CHANGE_STATUS_ERROR_KEYS: Record<number, TranslationKey> = {
  401: 'auth.sessionExpired',
  403: 'persons.error.accessDenied',
  404: 'persons.error.notFound',
  503: 'persons.email.error.providerUnavailable',
};

export function mapPersonEmailChangeError(error: unknown): PersonEmailChangeErrorMapping {
  if (!(error instanceof PersonApiError)) {
    return { fieldErrors: {}, generalError: 'persons.email.error.request' };
  }
  if (error.code === 'VALIDATION_ERROR') {
    const fieldErrors = mapFieldDetails(error.details, EMAIL_CHANGE_FIELD_BY_NAME);
    return {
      fieldErrors,
      generalError: Object.keys(fieldErrors).length === 0 ? 'persons.error.validation' : null,
    };
  }
  if (error.code === 'PERSON_EMAIL_ALREADY_EXISTS') {
    return { fieldErrors: { email: 'EMAIL_ALREADY_EXISTS' }, generalError: null };
  }
  const generalError =
    (error.code === null ? undefined : PERSON_EMAIL_CHANGE_CODE_ERROR_KEYS[error.code]) ??
    (error.status === null ? undefined : PERSON_EMAIL_CHANGE_STATUS_ERROR_KEYS[error.status]) ??
    'persons.email.error.request';
  return { fieldErrors: {}, generalError };
}

export function mapCancelPersonEmailChangeError(error: unknown): TranslationKey {
  if (error instanceof PersonApiError) {
    if (error.status === 401) {
      return 'auth.sessionExpired';
    }
    if (error.status === 403 || error.code === 'ACCESS_DENIED') {
      return 'persons.error.accessDenied';
    }
    if (error.status === 404 || error.code === 'PERSON_NOT_FOUND') {
      return 'persons.error.notFound';
    }
    if (error.code === 'IDENTITY_PROVIDER_UNAVAILABLE') {
      return 'persons.email.error.providerUnavailable';
    }
    if (error.code === 'INVALID_REQUEST') {
      return 'persons.error.invalidRequest';
    }
  }
  return 'persons.email.error.cancel';
}
