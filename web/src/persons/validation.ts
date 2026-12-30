import type { TranslationKey } from '../i18n/translations';

export type PersonField = 'lastName' | 'firstName' | 'birthDate' | 'email' | 'phone';

export type PersonFormErrorCode =
  | 'REQUIRED'
  | 'TOO_LONG'
  | 'INVALID_EMAIL'
  | 'INVALID_PHONE'
  | 'INVALID_BIRTH_DATE'
  | 'INVALID_LANGUAGE'
  | 'EMAIL_ALREADY_EXISTS'
  | 'INVALID';

export type PersonFormErrors = Partial<Record<PersonField, PersonFormErrorCode>>;

export type EmailChangeField = 'email';

export type EmailChangeFormErrors = Partial<Record<EmailChangeField, PersonFormErrorCode>>;

export interface EmailChangeFormValues {
  email: string;
}

export interface PersonFormValues {
  lastName: string;
  firstName: string;
  birthDate: string;
  email: string;
  phone: string;
}

export type ProfileEditableField = 'lastName' | 'firstName' | 'birthDate' | 'phone';

export type ProfileFormErrors = Partial<Record<ProfileEditableField, PersonFormErrorCode>>;

export interface ProfileFormValues {
  lastName: string;
  firstName: string;
  birthDate: string;
  phone: string;
}

export const MAX_NAME_LENGTH = 200;
export const MAX_EMAIL_LENGTH = 320;
export const MAX_PHONE_LENGTH = 40;
export const MIN_PHONE_DIGITS = 8;
export const MAX_PHONE_DIGITS = 15;

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE_PATTERN = /^\+?[0-9](?:[0-9 .()-]*[0-9])?$/;
const ISO_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

function pad(value: number): string {
  return String(value).padStart(2, '0');
}

function todayIsoDate(today: Date): string {
  return `${String(today.getFullYear())}-${pad(today.getMonth() + 1)}-${pad(today.getDate())}`;
}

function isRealCalendarDate(value: string): boolean {
  if (!ISO_DATE_PATTERN.test(value)) {
    return false;
  }
  const [yearText, monthText, dayText] = value.split('-');
  if (yearText === undefined || monthText === undefined || dayText === undefined) {
    return false;
  }
  const year = Number(yearText);
  const month = Number(monthText);
  const day = Number(dayText);
  const date = new Date(Date.UTC(year, month - 1, day));
  return (
    date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day
  );
}

function validateRequiredText(raw: string, maxLength: number): PersonFormErrorCode | undefined {
  const trimmed = raw.trim();
  if (trimmed.length === 0) {
    return 'REQUIRED';
  }
  if (trimmed.length > maxLength) {
    return 'TOO_LONG';
  }
  return undefined;
}

function validateBirthDate(value: string, today: Date): PersonFormErrorCode | undefined {
  const trimmed = value.trim();
  if (trimmed.length === 0) {
    return 'REQUIRED';
  }
  if (!isRealCalendarDate(trimmed) || trimmed > todayIsoDate(today)) {
    return 'INVALID_BIRTH_DATE';
  }
  return undefined;
}

export function validateEmail(value: string): PersonFormErrorCode | undefined {
  const normalized = value.trim().toLowerCase();
  if (normalized.length === 0) {
    return 'REQUIRED';
  }
  if (normalized.length > MAX_EMAIL_LENGTH) {
    return 'TOO_LONG';
  }
  if (!EMAIL_PATTERN.test(normalized)) {
    return 'INVALID_EMAIL';
  }
  return undefined;
}

function validatePhone(value: string): PersonFormErrorCode | undefined {
  const trimmed = value.trim();
  if (trimmed.length === 0) {
    return undefined;
  }
  if (trimmed.length > MAX_PHONE_LENGTH) {
    return 'TOO_LONG';
  }
  const digits = trimmed.replaceAll(/[^0-9]/g, '').length;
  if (!PHONE_PATTERN.test(trimmed) || digits < MIN_PHONE_DIGITS || digits > MAX_PHONE_DIGITS) {
    return 'INVALID_PHONE';
  }
  return undefined;
}

export function validatePersonForm(
  values: PersonFormValues,
  today: Date = new Date(),
): PersonFormErrors {
  const errors: PersonFormErrors = {};
  const lastNameError = validateRequiredText(values.lastName, MAX_NAME_LENGTH);
  if (lastNameError !== undefined) {
    errors.lastName = lastNameError;
  }
  const firstNameError = validateRequiredText(values.firstName, MAX_NAME_LENGTH);
  if (firstNameError !== undefined) {
    errors.firstName = firstNameError;
  }
  const birthDateError = validateBirthDate(values.birthDate, today);
  if (birthDateError !== undefined) {
    errors.birthDate = birthDateError;
  }
  const emailError = validateEmail(values.email);
  if (emailError !== undefined) {
    errors.email = emailError;
  }
  const phoneError = validatePhone(values.phone);
  if (phoneError !== undefined) {
    errors.phone = phoneError;
  }
  return errors;
}

export function personFieldErrorKey(code: PersonFormErrorCode): TranslationKey {
  switch (code) {
    case 'REQUIRED':
      return 'persons.validation.required';
    case 'TOO_LONG':
      return 'persons.validation.tooLong';
    case 'INVALID_EMAIL':
      return 'persons.validation.invalidEmail';
    case 'INVALID_PHONE':
      return 'persons.validation.invalidPhone';
    case 'INVALID_BIRTH_DATE':
      return 'persons.validation.invalidBirthDate';
    case 'INVALID_LANGUAGE':
      return 'persons.validation.invalidLanguage';
    case 'EMAIL_ALREADY_EXISTS':
      return 'persons.validation.emailAlreadyExists';
    case 'INVALID':
      return 'persons.validation.invalid';
  }
}

export function validateProfileForm(
  values: ProfileFormValues,
  today: Date = new Date(),
): ProfileFormErrors {
  const errors: ProfileFormErrors = {};
  const lastNameError = validateRequiredText(values.lastName, MAX_NAME_LENGTH);
  if (lastNameError !== undefined) {
    errors.lastName = lastNameError;
  }
  const firstNameError = validateRequiredText(values.firstName, MAX_NAME_LENGTH);
  if (firstNameError !== undefined) {
    errors.firstName = firstNameError;
  }
  const birthDateError = validateBirthDate(values.birthDate, today);
  if (birthDateError !== undefined) {
    errors.birthDate = birthDateError;
  }
  const phoneError = validatePhone(values.phone);
  if (phoneError !== undefined) {
    errors.phone = phoneError;
  }
  return errors;
}

export function validateEmailChangeForm(values: EmailChangeFormValues): EmailChangeFormErrors {
  const errors: EmailChangeFormErrors = {};
  const emailError = validateEmail(values.email);
  if (emailError !== undefined) {
    errors.email = emailError;
  }
  return errors;
}

export function clearFieldError<K extends string>(
  errors: Partial<Record<K, PersonFormErrorCode>>,
  field: K,
): Partial<Record<K, PersonFormErrorCode>> {
  const next: Partial<Record<K, PersonFormErrorCode>> = {};
  for (const key of Object.keys(errors) as K[]) {
    const code = errors[key];
    if (key !== field && code !== undefined) {
      next[key] = code;
    }
  }
  return next;
}
