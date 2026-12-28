import { describe, expect, it } from 'vitest';
import { isRtl, translate, TRANSLATIONS } from './translations';

describe('traductions', () => {
  it('fournit toutes les clés en français et en arabe avec des libellés non vides', () => {
    const frenchKeys = Object.keys(TRANSLATIONS.fr).sort();
    const arabicKeys = Object.keys(TRANSLATIONS.ar).sort();

    expect(arabicKeys).toEqual(frenchKeys);
    for (const key of frenchKeys) {
      expect(TRANSLATIONS.fr[key as keyof typeof TRANSLATIONS.fr].trim().length).toBeGreaterThan(0);
      expect(TRANSLATIONS.ar[key as keyof typeof TRANSLATIONS.ar].trim().length).toBeGreaterThan(0);
    }
  });

  it('traduit les écrans en français et en arabe', () => {
    expect(translate('fr', 'nav.dashboard')).toBe('Tableau de bord');
    expect(translate('ar', 'nav.dashboard')).toBe('لوحة التحكم');
    expect(translate('ar', 'profile.ADMINISTRATEUR')).toBe('مسؤول');
  });

  it('interpole les paramètres et laisse le gabarit intact si le paramètre manque', () => {
    expect(translate('fr', 'dashboard.greeting', { name: 'Marie' })).toBe('Bonjour Marie');
    expect(translate('ar', 'dashboard.greeting', { name: 'Marie' })).toBe('مرحبًا Marie');
    expect(translate('fr', 'dashboard.greeting', {})).toBe('Bonjour {name}');
  });

  it('indique la direction RTL pour l’arabe uniquement', () => {
    expect(isRtl('ar')).toBe(true);
    expect(isRtl('fr')).toBe(false);
  });

  it('traduit les actions d’administration des thèmes en français et en arabe', () => {
    expect(translate('fr', 'designSystem.setDefaultAction')).toBe('Définir par défaut');
    expect(translate('ar', 'designSystem.setDefaultAction')).toBe('تعيين كافتراضي');
    expect(translate('fr', 'designSystem.deleteAction')).toBe('Supprimer');
    expect(translate('ar', 'designSystem.deleteAction')).toBe('حذف');
    expect(translate('fr', 'designSystem.deleteSuccess', { label: 'Océan' })).toBe(
      'Le thème « Océan » a été supprimé.',
    );
    expect(translate('ar', 'designSystem.deleteSuccess', { label: 'Océan' })).toBe(
      'تم حذف المظهر «Océan».',
    );
    expect(translate('fr', 'designSystem.setDefaultSuccess', { label: 'Forêt' })).toBe(
      'Le thème « Forêt » est désormais le thème par défaut.',
    );
    expect(translate('ar', 'designSystem.error.themeDefault')).toBe(
      'لا يمكن حذف المظهر الافتراضي.',
    );
    expect(translate('fr', 'designSystem.deleteConfirmMessage', { label: 'Océan' })).toBe(
      'Le thème « Océan » sera définitivement supprimé. Les utilisateurs qui l’avaient choisi reviendront au thème par défaut.',
    );
    expect(translate('ar', 'designSystem.deleteConfirmMessage', { label: 'Océan' })).toBe(
      'سيُحذف المظهر «Océan» نهائيًا. سيعود المستخدمون الذين اختاروه إلى المظهر الافتراضي.',
    );
  });
});
