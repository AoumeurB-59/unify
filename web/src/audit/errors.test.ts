import { describe, expect, it } from 'vitest';
import { AuditApiError } from '../api/audit';
import { LoginHistoryApiError } from '../api/loginHistory';
import {
  auditErrorKey,
  classifyAuditError,
  classifyLoginHistoryError,
  loginHistoryErrorKey,
} from './errors';

describe('classification des erreurs du journal d’audit', () => {
  it('reconnaît l’expiration de session, l’accès refusé, la période et la requête invalides', () => {
    expect(classifyAuditError(new AuditApiError(401, null))).toBe('sessionExpired');
    expect(classifyAuditError(new AuditApiError(403, 'ACCESS_DENIED'))).toBe('accessDenied');
    expect(classifyAuditError(new AuditApiError(400, 'ACCESS_DENIED'))).toBe('accessDenied');
    expect(
      classifyAuditError(
        new AuditApiError(400, 'VALIDATION_ERROR', [{ field: 'period', code: 'INVALID_PERIOD' }]),
      ),
    ).toBe('invalidPeriod');
    expect(classifyAuditError(new AuditApiError(400, 'VALIDATION_ERROR', []))).toBe(
      'invalidRequest',
    );
    expect(classifyAuditError(new AuditApiError(400, 'INVALID_REQUEST', []))).toBe(
      'invalidRequest',
    );
    expect(classifyAuditError(new Error('réseau'))).toBe('retryable');
  });

  it('associe chaque raison à un message localisé', () => {
    expect(auditErrorKey('accessDenied')).toBe('audit.error.accessDenied');
    expect(auditErrorKey('sessionExpired')).toBe('auth.sessionExpired');
    expect(auditErrorKey('invalidPeriod')).toBe('audit.error.invalidPeriod');
    expect(auditErrorKey('invalidRequest')).toBe('audit.error.invalidRequest');
    expect(auditErrorKey('retryable')).toBe('audit.error.load');
  });
});

describe('classification des erreurs de l’historique des connexions', () => {
  it('reconnaît la session expirée, le compte inactif et les erreurs passagères', () => {
    expect(classifyLoginHistoryError(new LoginHistoryApiError(401, null))).toBe('sessionExpired');
    expect(classifyLoginHistoryError(new LoginHistoryApiError(403, 'ACCESS_DENIED'))).toBe(
      'inactive',
    );
    expect(classifyLoginHistoryError(new LoginHistoryApiError(404, 'ACCOUNT_NOT_FOUND'))).toBe(
      'inactive',
    );
    expect(classifyLoginHistoryError(new LoginHistoryApiError(400, 'ACCOUNT_NOT_FOUND'))).toBe(
      'inactive',
    );
    expect(classifyLoginHistoryError(new LoginHistoryApiError(400, 'ACCESS_DENIED'))).toBe(
      'inactive',
    );
    expect(classifyLoginHistoryError(new LoginHistoryApiError(500, null))).toBe('retryable');
    expect(classifyLoginHistoryError(new Error('réseau'))).toBe('retryable');
  });

  it('associe chaque raison à un message localisé', () => {
    expect(loginHistoryErrorKey('sessionExpired')).toBe('auth.sessionExpired');
    expect(loginHistoryErrorKey('inactive')).toBe('profile.accountInactive');
    expect(loginHistoryErrorKey('retryable')).toBe('loginHistory.error.load');
  });
});
