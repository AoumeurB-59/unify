import { PersonApiError, type PersonFieldErrorDetail } from '../api/persons';
import type { TranslationKey } from '../i18n/translations';
import type { PersonField, PersonFormErrorCode, PersonFormErrors } from './validation';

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

function mapFieldDetails(details: PersonFieldErrorDetail[]): PersonFormErrors {
  const fieldErrors: PersonFormErrors = {};
  for (const detail of details) {
    const field = FIELD_BY_NAME[detail.field];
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
      const fieldErrors = mapFieldDetails(error.details);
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
