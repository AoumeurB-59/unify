import { describe, expect, it } from 'vitest';
import { DesignSystemApiError } from '../api/designSystem';
import {
  classifyDesignSystemImportError,
  classifyDesignSystemLoadError,
  designSystemImportErrorKey,
  designSystemLoadErrorKey,
} from './errors';

describe('erreurs du design system', () => {
  it('classe les erreurs de chargement', () => {
    expect(classifyDesignSystemLoadError(new DesignSystemApiError(401, null))).toBe(
      'sessionExpired',
    );
    expect(classifyDesignSystemLoadError(new DesignSystemApiError(403, 'ACCESS_DENIED'))).toBe(
      'accessDenied',
    );
    expect(classifyDesignSystemLoadError(new DesignSystemApiError(500, null))).toBe('retryable');
    expect(classifyDesignSystemLoadError(new Error('réseau'))).toBe('retryable');
    expect(designSystemLoadErrorKey('accessDenied')).toBe('designSystem.error.accessDenied');
    expect(designSystemLoadErrorKey('sessionExpired')).toBe('auth.sessionExpired');
    expect(designSystemLoadErrorKey('retryable')).toBe('designSystem.error.load');
  });

  it('classe les erreurs d’import', () => {
    expect(classifyDesignSystemImportError(new DesignSystemApiError(401, null))).toBe(
      'sessionExpired',
    );
    expect(classifyDesignSystemImportError(new DesignSystemApiError(403, null))).toBe(
      'accessDenied',
    );
    expect(classifyDesignSystemImportError(new DesignSystemApiError(409, null))).toBe(
      'duplicateLabel',
    );
    expect(
      classifyDesignSystemImportError(
        new DesignSystemApiError(400, 'VALIDATION_ERROR', [{ field: 'label', code: 'REQUIRED' }]),
      ),
    ).toBe('validation');
    expect(classifyDesignSystemImportError(new DesignSystemApiError(500, null))).toBe('retryable');
    expect(classifyDesignSystemImportError('inattendu')).toBe('retryable');
    expect(designSystemImportErrorKey('duplicateLabel')).toBe('designSystem.error.duplicate');
    expect(designSystemImportErrorKey('validation')).toBe('designSystem.error.validation');
    expect(designSystemImportErrorKey('accessDenied')).toBe('designSystem.error.accessDenied');
    expect(designSystemImportErrorKey('sessionExpired')).toBe('auth.sessionExpired');
    expect(designSystemImportErrorKey('retryable')).toBe('designSystem.error.import');
  });
});
