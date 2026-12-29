import { describe, expect, it } from 'vitest';
import type { Language, TranslationKey, TranslationParams } from '../i18n/translations';
import { translate } from '../i18n/translations';
import { permissionLabel, samePermission } from './labels';

function translator(language: Language) {
  return (key: TranslationKey, params?: TranslationParams) => translate(language, key, params);
}

describe('permissionLabel', () => {
  it('compose le libellé localisé d’une permission connue en français et en arabe', () => {
    const permission = { module: 'identity', feature: 'account', action: 'READ' } as const;
    expect(permissionLabel(translator('fr'), permission)).toBe(
      'Identité — Comptes utilisateur — Lire',
    );
    expect(permissionLabel(translator('ar'), permission)).toBe(
      'الهوية — حسابات المستخدمين — قراءة',
    );
  });

  it('localise les permissions d’administration du design system', () => {
    const permission = { module: 'identity', feature: 'design-system', action: 'UPDATE' } as const;
    expect(permissionLabel(translator('fr'), permission)).toBe(
      'Identité — Thèmes du design system — Modifier',
    );
    expect(permissionLabel(translator('ar'), permission)).toBe(
      'الهوية — مظاهر نظام التصميم — تعديل',
    );
  });

  it('localise les permissions de gestion des Profils', () => {
    const permission = { module: 'identity', feature: 'profile', action: 'READ' } as const;
    expect(permissionLabel(translator('fr'), permission)).toBe('Identité — Profils — Lire');
    expect(permissionLabel(translator('en'), permission)).toBe('Identity — Profiles — Read');
    expect(permissionLabel(translator('ar'), permission)).toBe('الهوية — الملفات الشخصية — قراءة');
  });

  it('retombe sur les identifiants bruts pour un module ou une fonctionnalité inconnue', () => {
    const fr = translator('fr');
    expect(permissionLabel(fr, { module: 'inconnu', feature: 'x', action: 'UPDATE' })).toBe(
      'inconnu — x — Modifier',
    );
    expect(permissionLabel(fr, { module: 'identity', feature: 'inconnue', action: 'DELETE' })).toBe(
      'Identité — inconnue — Supprimer',
    );
  });
});

describe('samePermission', () => {
  it('compare module, fonctionnalité et action', () => {
    const read = { module: 'person', feature: 'person', action: 'READ' } as const;
    expect(samePermission(read, { ...read })).toBe(true);
    expect(samePermission(read, { ...read, action: 'CREATE' })).toBe(false);
    expect(samePermission(read, { ...read, module: 'identity' })).toBe(false);
    expect(samePermission(read, { ...read, feature: 'account' })).toBe(false);
  });
});
