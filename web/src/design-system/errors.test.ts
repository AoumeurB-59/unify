import { describe, expect, it } from 'vitest';
import { DesignSystemApiError } from '../api/designSystem';
import {
  classifyDesignSystemActionError,
  classifyDesignSystemImportError,
  classifyDesignSystemLoadError,
  designSystemActionErrorKey,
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

  it('classe les erreurs de suppression et de changement de thème par défaut', () => {
    expect(classifyDesignSystemActionError(new DesignSystemApiError(401, null))).toBe(
      'sessionExpired',
    );
    expect(classifyDesignSystemActionError(new DesignSystemApiError(403, 'ACCESS_DENIED'))).toBe(
      'accessDenied',
    );
    expect(
      classifyDesignSystemActionError(
        new DesignSystemApiError(404, 'DESIGN_SYSTEM_THEME_NOT_FOUND'),
      ),
    ).toBe('themeNotFound');
    expect(classifyDesignSystemActionError(new DesignSystemApiError(409, 'THEME_BUILT_IN'))).toBe(
      'themeBuiltIn',
    );
    expect(classifyDesignSystemActionError(new DesignSystemApiError(409, 'THEME_DEFAULT'))).toBe(
      'themeDefault',
    );
    expect(classifyDesignSystemActionError(new DesignSystemApiError(500, null))).toBe('retryable');
    expect(classifyDesignSystemActionError(new Error('réseau'))).toBe('retryable');

    expect(designSystemActionErrorKey('accessDenied', 'delete')).toBe(
      'designSystem.error.accessDenied',
    );
    expect(designSystemActionErrorKey('sessionExpired', 'setDefault')).toBe('auth.sessionExpired');
    expect(designSystemActionErrorKey('themeNotFound', 'delete')).toBe(
      'designSystem.error.themeNotFound',
    );
    expect(designSystemActionErrorKey('themeBuiltIn', 'delete')).toBe(
      'designSystem.error.themeBuiltIn',
    );
    expect(designSystemActionErrorKey('themeDefault', 'delete')).toBe(
      'designSystem.error.themeDefault',
    );
    expect(designSystemActionErrorKey('retryable', 'delete')).toBe('designSystem.error.delete');
    expect(designSystemActionErrorKey('retryable', 'setDefault')).toBe(
      'designSystem.error.setDefault',
    );
  });
});
