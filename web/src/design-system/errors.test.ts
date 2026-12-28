import { describe, expect, it } from 'vitest';
import { DesignSystemApiError } from '../api/designSystem';
import {
  classifyDesignSystemActionError,
  classifyDesignSystemFontError,
  classifyDesignSystemImportError,
  classifyDesignSystemLoadError,
  designSystemActionErrorKey,
  designSystemFontErrorKey,
  designSystemFontFieldErrorKey,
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

  it('classe les erreurs des polices par code API', () => {
    expect(classifyDesignSystemFontError(new DesignSystemApiError(401, null))).toBe(
      'sessionExpired',
    );
    expect(classifyDesignSystemFontError(new DesignSystemApiError(403, 'ACCESS_DENIED'))).toBe(
      'accessDenied',
    );
    expect(classifyDesignSystemFontError(new DesignSystemApiError(400, 'VALIDATION_ERROR'))).toBe(
      'validation',
    );
    expect(classifyDesignSystemFontError(new DesignSystemApiError(404, 'FONT_NOT_FOUND'))).toBe(
      'fontNotFound',
    );
    expect(classifyDesignSystemFontError(new DesignSystemApiError(409, 'FONT_BUILT_IN'))).toBe(
      'fontBuiltIn',
    );
    expect(classifyDesignSystemFontError(new DesignSystemApiError(409, 'FONT_IN_USE'))).toBe(
      'fontInUse',
    );
    expect(
      classifyDesignSystemFontError(new DesignSystemApiError(409, 'FONT_KEY_ALREADY_EXISTS')),
    ).toBe('fontKeyExists');
    expect(
      classifyDesignSystemFontError(new DesignSystemApiError(409, 'FONT_LABEL_ALREADY_EXISTS')),
    ).toBe('fontLabelExists');
    expect(classifyDesignSystemFontError(new DesignSystemApiError(409, 'AUTRE'))).toBe('conflict');
    expect(classifyDesignSystemFontError(new DesignSystemApiError(500, null))).toBe('retryable');
    expect(classifyDesignSystemFontError(new Error('réseau'))).toBe('retryable');

    expect(designSystemFontErrorKey('accessDenied', 'import')).toBe(
      'designSystem.error.fontAccessDenied',
    );
    expect(designSystemFontErrorKey('sessionExpired', 'delete')).toBe('auth.sessionExpired');
    expect(designSystemFontErrorKey('validation', 'import')).toBe(
      'designSystem.error.fontValidation',
    );
    expect(designSystemFontErrorKey('fontNotFound', 'delete')).toBe(
      'designSystem.error.fontNotFound',
    );
    expect(designSystemFontErrorKey('fontBuiltIn', 'delete')).toBe(
      'designSystem.error.fontBuiltIn',
    );
    expect(designSystemFontErrorKey('fontInUse', 'delete')).toBe('designSystem.error.fontInUse');
    expect(designSystemFontErrorKey('fontKeyExists', 'import')).toBe(
      'designSystem.error.fontKeyExists',
    );
    expect(designSystemFontErrorKey('fontLabelExists', 'import')).toBe(
      'designSystem.error.fontLabelExists',
    );
    expect(designSystemFontErrorKey('conflict', 'import')).toBe('designSystem.error.fontConflict');
    expect(designSystemFontErrorKey('retryable', 'import')).toBe('designSystem.error.fontImport');
    expect(designSystemFontErrorKey('retryable', 'delete')).toBe('designSystem.error.fontDelete');
  });

  it('associe chaque champ et code de validation d’une police à un message', () => {
    expect(designSystemFontFieldErrorKey('key', 'REQUIRED')).toBe('designSystem.fontKeyRequired');
    expect(designSystemFontFieldErrorKey('key', 'TOO_LONG')).toBe('designSystem.fontKeyTooLong');
    expect(designSystemFontFieldErrorKey('key', 'INVALID_FONT_KEY')).toBe(
      'designSystem.fontKeyInvalid',
    );
    expect(designSystemFontFieldErrorKey('label', 'REQUIRED')).toBe(
      'designSystem.fontLabelRequired',
    );
    expect(designSystemFontFieldErrorKey('label', 'TOO_LONG')).toBe(
      'designSystem.fontLabelTooLong',
    );
    expect(designSystemFontFieldErrorKey('category', 'REQUIRED')).toBe(
      'designSystem.fontCategoryRequired',
    );
    expect(designSystemFontFieldErrorKey('category', 'INVALID_CATEGORY')).toBe(
      'designSystem.fontCategoryInvalid',
    );
    expect(designSystemFontFieldErrorKey('file', 'REQUIRED')).toBe('designSystem.fontFileRequired');
    expect(designSystemFontFieldErrorKey('file', 'INVALID_FONT_FILE')).toBe(
      'designSystem.fontFileInvalid',
    );
    expect(designSystemFontFieldErrorKey('file', 'FILE_TOO_LARGE')).toBe(
      'designSystem.fontFileTooLarge',
    );
    expect(designSystemFontFieldErrorKey('inconnu', 'REQUIRED')).toBeNull();
    expect(designSystemFontFieldErrorKey('key', 'INCONNU')).toBeNull();
    expect(designSystemFontFieldErrorKey('label', 'INVALID_FONT_KEY')).toBeNull();
    expect(designSystemFontFieldErrorKey('category', 'REQUIRED_INCONNU')).toBeNull();
    expect(designSystemFontFieldErrorKey('file', 'REQUIRED_INCONNU')).toBeNull();
  });
});
