import { PersonApiError, type PersonFieldErrorDetail } from '../api/persons';
import { ProfileApiError } from '../api/profile';
import type { TranslationKey } from '../i18n/translations';
import type {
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

const PROFILE_FIELD_BY_NAME: Record<string, ProfileEditableField> = {
  lastName: 'lastName',
  firstName: 'firstName',
  phone: 'phone',
};

const PROFILE_ERROR_KEYS: Record<string, TranslationKey> = {
  PERSON_ANONYMIZED: 'profile.error.anonymized',
  ACCESS_DENIED: 'profile.error.accessDenied',
  ACCOUNT_NOT_FOUND: 'profile.accountInactive',
  INVALID_REQUEST: 'profile.error.invalidRequest',
};

function profileGeneralErrorKey(error: ProfileApiError): TranslationKey {
  const key = error.code === null ? undefined : PROFILE_ERROR_KEYS[error.code];
  if (key !== undefined) {
    return key;
  }
  if (error.status === 401) {
    return 'auth.sessionExpired';
  }
  if (error.status === 403) {
    return 'profile.error.accessDenied';
  }
  if (error.status === 404) {
    return 'profile.accountInactive';
  }
  if (error.status === 409) {
    return 'profile.error.anonymized';
  }
  return 'profile.error.update';
}

export function mapUpdateProfileError(error: unknown): UpdateProfileErrorMapping {
  if (!(error instanceof ProfileApiError)) {
    return { fieldErrors: {}, generalError: 'profile.error.update' };
  }
  if (error.code === 'VALIDATION_ERROR') {
    const fieldErrors = mapFieldDetails(error.details, PROFILE_FIELD_BY_NAME);
    return {
      fieldErrors,
      generalError: Object.keys(fieldErrors).length === 0 ? 'profile.error.validation' : null,
    };
  }
  return { fieldErrors: {}, generalError: profileGeneralErrorKey(error) };
}
