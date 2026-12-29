import { describe, expect, it } from 'vitest';
import { AccountApiError } from '../api/accounts';
import { PersonApiError } from '../api/persons';
import {
  accountLoadErrorKey,
  classifyAccountLoadError,
  mapAccountMutationError,
  mapAnonymizeError,
} from './errors';

describe('chargement du Compte utilisateur', () => {
  it('classe les erreurs de chargement', () => {
    expect(classifyAccountLoadError(new AccountApiError(401, null))).toBe('sessionExpired');
    expect(classifyAccountLoadError(new AccountApiError(403, 'ACCESS_DENIED'))).toBe(
      'accessDenied',
    );
    expect(classifyAccountLoadError(new AccountApiError(404, 'ACCOUNT_NOT_FOUND'))).toBe('absent');
    expect(classifyAccountLoadError(new AccountApiError(404, null))).toBe('absent');
    expect(classifyAccountLoadError(new AccountApiError(500, null))).toBe('retryable');
    expect(classifyAccountLoadError(new Error('réseau'))).toBe('retryable');
  });

  it('associe un message localisé à chaque erreur de chargement', () => {
    expect(accountLoadErrorKey('accessDenied')).toBe('accounts.error.accessDenied');
    expect(accountLoadErrorKey('sessionExpired')).toBe('auth.sessionExpired');
    expect(accountLoadErrorKey('retryable')).toBe('accounts.error.load');
  });
});

describe('erreurs métier des actions sur le Compte utilisateur', () => {
  it.each([
    [new AccountApiError(401, null), 'auth.sessionExpired'],
    [new AccountApiError(403, 'ACCESS_DENIED'), 'accounts.error.accessDenied'],
    [new AccountApiError(404, 'ACCOUNT_NOT_FOUND'), 'accounts.error.accountNotFound'],
    [new AccountApiError(404, 'PERSON_NOT_FOUND'), 'accounts.error.personNotFound'],
    [new AccountApiError(404, 'PROFILE_NOT_FOUND'), 'accounts.error.profileNotFound'],
    [
      new AccountApiError(409, 'ACCOUNT_ALREADY_EXISTS_FOR_PERSON'),
      'accounts.error.accountAlreadyExists',
    ],
    [new AccountApiError(409, 'ACCOUNT_CONFLICT'), 'accounts.error.accountConflict'],
    [
      new AccountApiError(409, 'INVITATION_ALREADY_ACCEPTED'),
      'accounts.error.invitationAlreadyAccepted',
    ],
    [new AccountApiError(409, 'PROFILE_ALREADY_ASSIGNED'), 'accounts.error.profileAlreadyAssigned'],
    [new AccountApiError(409, 'PROFILE_NOT_ASSIGNED'), 'accounts.error.profileNotAssigned'],
    [
      new AccountApiError(409, 'SELF_SERVICE_PROFILE_REQUIRED'),
      'accounts.error.selfServiceProfileRequired',
    ],
    [new AccountApiError(409, 'ACCOUNT_ALREADY_DISABLED'), 'accounts.error.accountAlreadyDisabled'],
    [new AccountApiError(409, 'ACCOUNT_ALREADY_ACTIVE'), 'accounts.error.accountAlreadyActive'],
    [
      new AccountApiError(503, 'IDENTITY_PROVIDER_UNAVAILABLE'),
      'accounts.error.identityProviderUnavailable',
    ],
    [new AccountApiError(400, 'INVALID_REQUEST'), 'accounts.error.invalidRequest'],
    [
      new AccountApiError(400, 'VALIDATION_ERROR', [{ field: 'profiles', code: 'REQUIRED' }]),
      'accounts.error.profilesRequired',
    ],
    [
      new AccountApiError(400, 'VALIDATION_ERROR', [
        { field: 'profiles', code: 'INVALID_PROFILE' },
      ]),
      'accounts.error.invalidProfile',
    ],
    [
      new AccountApiError(400, 'VALIDATION_ERROR', [{ field: 'profile', code: 'REQUIRED' }]),
      'accounts.error.invalidProfile',
    ],
    [new AccountApiError(400, 'VALIDATION_ERROR', []), 'accounts.error.actionFailed'],
    [new AccountApiError(500, null), 'accounts.error.actionFailed'],
    [new Error('réseau'), 'accounts.error.actionFailed'],
  ])('associe %s au message %s', (error, key) => {
    expect(mapAccountMutationError(error)).toBe(key);
  });
});

describe('erreurs de l’anonymisation RGPD', () => {
  it.each([
    [new PersonApiError(401, null), 'auth.sessionExpired'],
    [new PersonApiError(403, 'ACCESS_DENIED'), 'accounts.error.accessDenied'],
    [new PersonApiError(404, 'PERSON_NOT_FOUND'), 'accounts.error.personNotFound'],
    [
      new PersonApiError(503, 'IDENTITY_PROVIDER_UNAVAILABLE'),
      'accounts.error.identityProviderUnavailable',
    ],
    [new PersonApiError(400, 'INVALID_REQUEST'), 'accounts.error.invalidRequest'],
    [new PersonApiError(500, null), 'accounts.error.anonymizeFailed'],
    [new Error('réseau'), 'accounts.error.anonymizeFailed'],
  ])('associe %s au message %s', (error, key) => {
    expect(mapAnonymizeError(error)).toBe(key);
  });
});
