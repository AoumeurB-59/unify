import { PROFILE_COLORS, type ProfileColor, type ProfileInput } from '../api/profile';
import type { TranslationKey } from '../i18n/translations';
import { profileValidationCodeKey, type ProfileFieldErrors } from './errors';

export const PROFILE_NAME_MAX_LENGTH = 80;
export const PROFILE_DESCRIPTION_MAX_LENGTH = 500;

export interface ProfileFormValues {
  nameFr: string;
  nameAr: string;
  nameEn: string;
  descriptionFr: string;
  descriptionAr: string;
  descriptionEn: string;
  color: ProfileColor;
  mfaRequired: boolean;
}

const NAME_FIELDS = ['nameFr', 'nameAr', 'nameEn'] as const;
const DESCRIPTION_FIELDS = ['descriptionFr', 'descriptionAr', 'descriptionEn'] as const;

function isProfileColor(value: string): value is ProfileColor {
  return (PROFILE_COLORS as readonly string[]).includes(value);
}

function nameError(value: string): TranslationKey | null {
  const trimmed = value.trim();
  if (trimmed.length === 0) {
    return profileValidationCodeKey('REQUIRED');
  }
  return trimmed.length > PROFILE_NAME_MAX_LENGTH ? profileValidationCodeKey('TOO_LONG') : null;
}

function descriptionError(value: string): TranslationKey | null {
  return value.trim().length > PROFILE_DESCRIPTION_MAX_LENGTH
    ? profileValidationCodeKey('TOO_LONG')
    : null;
}

export function validateProfileForm(values: ProfileFormValues): ProfileFieldErrors {
  const errors: ProfileFieldErrors = {};
  for (const field of NAME_FIELDS) {
    const error = nameError(values[field]);
    if (error !== null) {
      errors[field] = error;
    }
  }
  for (const field of DESCRIPTION_FIELDS) {
    const error = descriptionError(values[field]);
    if (error !== null) {
      errors[field] = error;
    }
  }
  if (!isProfileColor(values.color)) {
    errors.color = profileValidationCodeKey('INVALID_COLOR');
  }
  return errors;
}

function nullableTrimmed(value: string): string | null {
  const trimmed = value.trim();
  return trimmed.length === 0 ? null : trimmed;
}

export function toProfileInput(values: ProfileFormValues): ProfileInput {
  return {
    nameFr: values.nameFr.trim(),
    nameAr: values.nameAr.trim(),
    nameEn: values.nameEn.trim(),
    descriptionFr: nullableTrimmed(values.descriptionFr),
    descriptionAr: nullableTrimmed(values.descriptionAr),
    descriptionEn: nullableTrimmed(values.descriptionEn),
    color: values.color,
    mfaRequired: values.mfaRequired,
  };
}
