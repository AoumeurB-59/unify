import { ProfileApiError } from '../api/profile';
import type { TranslationKey } from '../i18n/translations';

const CODE_ERROR_KEYS: Record<string, TranslationKey> = {
  INVALID_EMAIL_CHANGE_TOKEN: 'emailConfirmation.error.invalidToken',
  VALIDATION_ERROR: 'emailConfirmation.error.invalidToken',
  INVALID_REQUEST: 'emailConfirmation.error.invalidToken',
  PERSON_ANONYMIZED: 'emailConfirmation.error.invalidToken',
  PERSON_EMAIL_ALREADY_EXISTS: 'emailConfirmation.error.addressUnavailable',
  IDENTITY_PROVIDER_UNAVAILABLE: 'emailConfirmation.error.serviceUnavailable',
};

function statusErrorKey(status: number | null): TranslationKey {
  switch (status) {
    case 400:
      return 'emailConfirmation.error.invalidToken';
    case 409:
      return 'emailConfirmation.error.addressUnavailable';
    case 503:
      return 'emailConfirmation.error.serviceUnavailable';
    default:
      return 'emailConfirmation.error.generic';
  }
}

/**
 * Traduit une erreur de confirmation publique en clé de message localisé, sans jamais exposer de
 * valeur d'adresse ni de détail technique.
 */
export function confirmEmailChangeErrorKey(error: unknown): TranslationKey {
  if (!(error instanceof ProfileApiError)) {
    return 'emailConfirmation.error.serviceUnavailable';
  }
  const byCode = error.code === null ? undefined : CODE_ERROR_KEYS[error.code];
  return byCode ?? statusErrorKey(error.status);
}
