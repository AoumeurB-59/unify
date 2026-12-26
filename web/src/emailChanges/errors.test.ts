import { describe, expect, it } from 'vitest';
import { ProfileApiError } from '../api/profile';
import { confirmEmailChangeErrorKey } from './errors';

describe('confirmEmailChangeErrorKey', () => {
  it('mappe un jeton invalide, expiré ou déjà utilisé sur le message de lien invalide', () => {
    expect(
      confirmEmailChangeErrorKey(new ProfileApiError(400, 'Message', 'INVALID_EMAIL_CHANGE_TOKEN')),
    ).toBe('emailConfirmation.error.invalidToken');
    expect(
      confirmEmailChangeErrorKey(new ProfileApiError(400, 'Message', 'VALIDATION_ERROR')),
    ).toBe('emailConfirmation.error.invalidToken');
    expect(
      confirmEmailChangeErrorKey(new ProfileApiError(409, 'Message', 'PERSON_ANONYMIZED')),
    ).toBe('emailConfirmation.error.invalidToken');
  });

  it('mappe une adresse indisponible sur son message dédié', () => {
    expect(
      confirmEmailChangeErrorKey(
        new ProfileApiError(409, 'Message', 'PERSON_EMAIL_ALREADY_EXISTS'),
      ),
    ).toBe('emailConfirmation.error.addressUnavailable');
  });

  it('mappe la 503 et une panne réseau sur le service indisponible', () => {
    expect(
      confirmEmailChangeErrorKey(
        new ProfileApiError(503, 'Message', 'IDENTITY_PROVIDER_UNAVAILABLE'),
      ),
    ).toBe('emailConfirmation.error.serviceUnavailable');
    expect(confirmEmailChangeErrorKey(new TypeError('Failed to fetch'))).toBe(
      'emailConfirmation.error.serviceUnavailable',
    );
  });

  it('mappe une autre erreur API sur le message générique', () => {
    expect(confirmEmailChangeErrorKey(new ProfileApiError(500, 'Message', null))).toBe(
      'emailConfirmation.error.generic',
    );
    expect(confirmEmailChangeErrorKey('erreur inattendue')).toBe(
      'emailConfirmation.error.serviceUnavailable',
    );
  });
});
