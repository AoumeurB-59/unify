import { describe, expect, it } from 'vitest';
import { PermissionMatrixApiError } from '../api/permissions';
import {
  classifyPermissionLoadError,
  mapPermissionMutationError,
  permissionErrorKey,
} from './errors';

describe('classifyPermissionLoadError', () => {
  it('distingue session expirée, accès refusé et erreur réessayable', () => {
    expect(classifyPermissionLoadError(new PermissionMatrixApiError(401, null))).toBe(
      'sessionExpired',
    );
    expect(classifyPermissionLoadError(new PermissionMatrixApiError(403, null))).toBe(
      'accessDenied',
    );
    expect(classifyPermissionLoadError(new PermissionMatrixApiError(null, 'ACCESS_DENIED'))).toBe(
      'accessDenied',
    );
    expect(classifyPermissionLoadError(new PermissionMatrixApiError(500, null))).toBe('retryable');
    expect(classifyPermissionLoadError(new Error('réseau'))).toBe('retryable');
  });
});

describe('permissionErrorKey', () => {
  it('choisit le message de chargement selon le périmètre', () => {
    expect(permissionErrorKey('accessDenied')).toBe('permissions.error.accessDenied');
    expect(permissionErrorKey('sessionExpired')).toBe('auth.sessionExpired');
    expect(permissionErrorKey('retryable')).toBe('permissions.error.load');
    expect(permissionErrorKey('retryable', 'history')).toBe('permissions.historyError');
    expect(permissionErrorKey('accessDenied', 'history')).toBe('permissions.error.accessDenied');
    expect(permissionErrorKey('sessionExpired', 'history')).toBe('auth.sessionExpired');
  });
});

describe('mapPermissionMutationError', () => {
  it.each([
    [new PermissionMatrixApiError(401, null), 'auth.sessionExpired'],
    [new PermissionMatrixApiError(403, null), 'permissions.error.accessDenied'],
    [new PermissionMatrixApiError(null, 'ACCESS_DENIED'), 'permissions.error.accessDenied'],
    [new PermissionMatrixApiError(409, 'PROTECTED_PERMISSION'), 'permissions.error.protected'],
    [
      new PermissionMatrixApiError(409, 'PERMISSION_ALREADY_GRANTED'),
      'permissions.error.alreadyGranted',
    ],
    [new PermissionMatrixApiError(409, 'PERMISSION_NOT_GRANTED'), 'permissions.error.notGranted'],
    [
      new PermissionMatrixApiError(400, 'VALIDATION_ERROR', [
        { field: 'permission', code: 'UNKNOWN_PERMISSION' },
      ]),
      'permissions.error.unknown',
    ],
    [new PermissionMatrixApiError(400, 'VALIDATION_ERROR'), 'permissions.error.invalidRequest'],
    [new PermissionMatrixApiError(400, 'INVALID_REQUEST'), 'permissions.error.invalidRequest'],
    [new PermissionMatrixApiError(500, null), 'permissions.error.update'],
    [new Error('réseau'), 'permissions.error.update'],
  ])('associe une erreur HTTP ou réseau à son message localisé', (error, expected) => {
    expect(mapPermissionMutationError(error)).toBe(expected);
  });
});
