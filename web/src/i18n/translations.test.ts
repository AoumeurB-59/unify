import { describe, expect, it } from 'vitest';
import { LANGUAGES, LANGUAGE_LABELS, isRtl, translate, TRANSLATIONS } from './translations';

describe('traductions', () => {
  it('fournit toutes les clés en français, en arabe et en anglais avec des libellés non vides', () => {
    const frenchKeys = Object.keys(TRANSLATIONS.fr).sort();
    const arabicKeys = Object.keys(TRANSLATIONS.ar).sort();
    const englishKeys = Object.keys(TRANSLATIONS.en).sort();

    expect(arabicKeys).toEqual(frenchKeys);
    expect(englishKeys).toEqual(frenchKeys);
    for (const key of frenchKeys) {
      expect(TRANSLATIONS.fr[key as keyof typeof TRANSLATIONS.fr].trim().length).toBeGreaterThan(0);
      expect(TRANSLATIONS.ar[key as keyof typeof TRANSLATIONS.ar].trim().length).toBeGreaterThan(0);
      expect(TRANSLATIONS.en[key as keyof typeof TRANSLATIONS.en].trim().length).toBeGreaterThan(0);
    }
  });

  it('propose les trois langues avec leurs libellés natifs', () => {
    expect(LANGUAGES).toEqual(['fr', 'ar', 'en']);
    expect(LANGUAGE_LABELS).toEqual({
      fr: 'Français',
      ar: 'العربية',
      en: 'English',
    });
  });

  it('traduit les écrans en français, en arabe et en anglais', () => {
    expect(translate('fr', 'nav.dashboard')).toBe('Tableau de bord');
    expect(translate('ar', 'nav.dashboard')).toBe('لوحة التحكم');
    expect(translate('en', 'nav.dashboard')).toBe('Dashboard');
    expect(translate('ar', 'profile.ADMINISTRATEUR')).toBe('مسؤول');
    expect(translate('en', 'profile.ADMINISTRATEUR')).toBe('Administrator');
    expect(translate('en', 'profile.PERSONNEL_ADMINISTRATIF')).toBe('Administrative staff');
    expect(translate('en', 'profile.INTERVENANT')).toBe('Instructor');
    expect(translate('en', 'profile.ELEVE_ADHERENT')).toBe('Student / Member');
    expect(translate('en', 'profile.PARENT_RESPONSABLE_LEGAL')).toBe('Parent / Legal guardian');
  });

  it('interpole les paramètres et laisse le gabarit intact si le paramètre manque', () => {
    expect(translate('fr', 'dashboard.greeting', { name: 'Marie' })).toBe('Bonjour Marie');
    expect(translate('ar', 'dashboard.greeting', { name: 'Marie' })).toBe('مرحبًا Marie');
    expect(translate('en', 'dashboard.greeting', { name: 'Marie' })).toBe('Hello Marie');
    expect(translate('fr', 'dashboard.greeting', {})).toBe('Bonjour {name}');
    expect(translate('en', 'dashboard.greeting', {})).toBe('Hello {name}');
  });

  it('indique la direction RTL pour l’arabe uniquement', () => {
    expect(isRtl('ar')).toBe(true);
    expect(isRtl('fr')).toBe(false);
    expect(isRtl('en')).toBe(false);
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
