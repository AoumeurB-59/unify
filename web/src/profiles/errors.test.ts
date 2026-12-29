import { describe, expect, it } from 'vitest';
import { ProfileApiError } from '../api/profile';
import {
  classifyProfileLoadError,
  mapProfileMutationError,
  profileFieldErrors,
  profileLoadErrorKey,
} from './errors';

describe('erreurs de chargement des Profils', () => {
  it('classe les erreurs de chargement', () => {
    expect(classifyProfileLoadError(new ProfileApiError(401, 'HTTP 401'))).toBe('sessionExpired');
    expect(
      classifyProfileLoadError(new ProfileApiError(403, 'Accès refusé.', 'ACCESS_DENIED')),
    ).toBe('accessDenied');
    expect(classifyProfileLoadError(new ProfileApiError(500, 'HTTP 500'))).toBe('retryable');
    expect(classifyProfileLoadError(new Error('réseau'))).toBe('retryable');
  });

  it('associe un message localisé à chaque erreur de chargement', () => {
    expect(profileLoadErrorKey('accessDenied')).toBe('profiles.error.accessDenied');
    expect(profileLoadErrorKey('sessionExpired')).toBe('auth.sessionExpired');
    expect(profileLoadErrorKey('retryable')).toBe('profiles.error.load');
  });
});

describe('erreurs de mutation des Profils', () => {
  it.each([
    [new ProfileApiError(401, 'HTTP 401'), 'auth.sessionExpired'],
    [new ProfileApiError(403, 'Accès refusé.', 'ACCESS_DENIED'), 'profiles.error.accessDenied'],
    [new ProfileApiError(404, 'Introuvable.', 'PROFILE_NOT_FOUND'), 'profiles.error.notFound'],
    [new ProfileApiError(409, 'Figé.', 'PROFILE_IMMUTABLE'), 'profiles.error.immutable'],
    [new ProfileApiError(409, 'Intégré.', 'PROFILE_UNDELETABLE'), 'profiles.error.undeletable'],
    [new ProfileApiError(409, 'Attribué.', 'PROFILE_ASSIGNED'), 'profiles.error.assigned'],
    [new ProfileApiError(400, 'Invalide.', 'VALIDATION_ERROR'), 'profiles.error.validation'],
    [new ProfileApiError(500, 'HTTP 500'), 'profiles.error.actionFailed'],
    [new Error('réseau'), 'profiles.error.actionFailed'],
  ])('associe %s au message %s', (error, key) => {
    expect(mapProfileMutationError(error)).toBe(key);
  });

  it('extrait les erreurs par champ d’une validation', () => {
    const error = new ProfileApiError(400, 'Requête invalide', 'VALIDATION_ERROR', [
      { field: 'nameFr', code: 'REQUIRED' },
      { field: 'nameAr', code: 'NAME_ALREADY_EXISTS' },
      { field: 'descriptionEn', code: 'TOO_LONG' },
      { field: 'color', code: 'INVALID_COLOR' },
      { field: 'inconnu', code: 'REQUIRED' },
    ]);
    expect(profileFieldErrors(error)).toEqual({
      nameFr: 'profiles.validation.required',
      nameAr: 'profiles.validation.nameAlreadyExists',
      descriptionEn: 'profiles.validation.tooLong',
      color: 'profiles.validation.invalidColor',
    });
  });
});
