import { render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ProfileDetails, UserProfile } from '../api/profile';
import { LANGUAGE_STORAGE_KEY, type Language } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { makeProfile } from '../test/fixtures';
import { DashboardPage } from './DashboardPage';

const BUILT_IN_DETAILS = makeProfile().profileDetails;

const CUSTOM_WITH_DESCRIPTIONS: ProfileDetails = {
  code: 'COORDONNATEURS',
  nameFr: 'Coordinateurs',
  nameAr: 'المنسقون',
  nameEn: 'Coordinators',
  descriptionFr: 'Coordonne les bénévoles.',
  descriptionAr: 'ينسق المتطوعين.',
  descriptionEn: 'Coordinates volunteers.',
  color: 'info',
};

const CUSTOM_FRENCH_ONLY: ProfileDetails = {
  code: 'BENEVOLES',
  nameFr: 'Bénévoles',
  nameAr: 'المتطوعون',
  nameEn: 'Volunteers',
  descriptionFr: 'Description française seule.',
  descriptionAr: null,
  descriptionEn: null,
  color: 'warning',
};

const CUSTOM_WITHOUT_DESCRIPTION: ProfileDetails = {
  code: 'SUIVI',
  nameFr: 'Suivi',
  nameAr: 'المتابعة',
  nameEn: 'Follow-up',
  descriptionFr: null,
  descriptionAr: null,
  descriptionEn: null,
  color: 'success',
};

const GENERIC_DESCRIPTION: Record<Language, string> = {
  fr: 'Ce Profil personnalisé ouvre accès aux fonctionnalités autorisées.',
  ar: 'يفتح هذا الملف الشخصي المخصص الوصول إلى الوظائف المسموح بها.',
  en: 'This custom profile grants access to the authorised features.',
};

function renderDashboard(profileOverrides: Partial<UserProfile>, language: Language = 'fr') {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  const profileDetails = profileOverrides.profileDetails ?? [CUSTOM_WITH_DESCRIPTIONS];
  const profiles =
    profileOverrides.profiles ??
    (profileDetails.length > 0
      ? profileDetails.map((details) => details.code)
      : ['PROFIL_PERSONNALISE']);
  const profile = makeProfile({
    ...profileOverrides,
    profiles,
    profileDetails,
  });
  return render(
    <PreferencesProvider>
      <DashboardPage profile={profile} />
    </PreferencesProvider>,
  );
}

function headingNames(): string[] {
  return screen.getAllByRole('heading', { level: 4 }).map((heading) => heading.textContent);
}

beforeEach(() => {
  window.localStorage.clear();
  vi.useFakeTimers();
  vi.setSystemTime(new Date('2026-12-21T14:05:00Z'));
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe('DashboardPage — cartes des Profils personnalisés', () => {
  it('conserve les Profils intégrés dans l’ordre canonique puis ajoute une carte générique par Profil personnalisé', () => {
    renderDashboard({
      profiles: ['COORDONNATEURS', 'PARENT_RESPONSABLE_LEGAL', 'ADMINISTRATEUR'],
      profileDetails: [CUSTOM_WITH_DESCRIPTIONS, ...BUILT_IN_DETAILS],
    });

    expect(headingNames()).toEqual([
      'Administration',
      'Espace Parent / Responsable légal',
      'Coordinateurs',
    ]);
    expect(screen.getAllByRole('article')).toHaveLength(3);
    expect(
      screen.getByRole('heading', { level: 4, name: 'Coordinateurs' }).closest('article'),
    ).toHaveTextContent('Coordonne les bénévoles.');
    expect(
      screen.queryByRole('heading', { level: 4, name: 'Espace Coordinateurs' }),
    ).not.toBeInTheDocument();
  }, 15_000);

  it('affiche titre, couleur et description dans la langue active en FR, AR RTL et EN LTR', () => {
    const cases: [Language, string, string, string, 'rtl' | 'ltr', string][] = [
      ['fr', 'Coordinateurs', 'Coordonne les bénévoles.', 'text-info', 'ltr', 'Français'],
      ['ar', 'المنسقون', 'ينسق المتطوعين.', 'text-info', 'rtl', 'العربية'],
      ['en', 'Coordinators', 'Coordinates volunteers.', 'text-info', 'ltr', 'English'],
    ];

    for (const [language, name, description, badgeClass, dir] of cases) {
      const { unmount } = renderDashboard({}, language);

      expect(document.documentElement.lang).toBe(language);
      expect(document.documentElement.dir).toBe(dir);
      const heading = screen.getByRole('heading', { level: 4, name });
      expect(heading).toBeInTheDocument();
      const card = heading.closest('article');
      if (card === null) {
        throw new Error('Carte du Profil personnalisé introuvable');
      }
      expect(within(card).getByText(description)).toBeInTheDocument();
      const badge = within(card).getByText(name).closest('[data-slot="badge"]');
      expect(badge?.className).toContain(badgeClass);
      expect(card).toHaveAttribute('aria-labelledby', heading.id);

      unmount();
    }
  }, 15_000);

  it('replie sur la description française puis sur la phrase générique localisée', () => {
    const first = renderDashboard({ profileDetails: [CUSTOM_FRENCH_ONLY] }, 'en');
    expect(screen.getByText('Description française seule.')).toBeInTheDocument();
    first.unmount();

    const second = renderDashboard({ profileDetails: [CUSTOM_FRENCH_ONLY] }, 'ar');
    expect(screen.getByText('Description française seule.')).toBeInTheDocument();
    second.unmount();

    for (const language of ['fr', 'ar', 'en'] as const) {
      const view = renderDashboard({ profileDetails: [CUSTOM_WITHOUT_DESCRIPTION] }, language);
      expect(screen.getByText(GENERIC_DESCRIPTION[language])).toBeInTheDocument();
      view.unmount();
    }
  }, 15_000);

  it('retombe sur le code et la phrase générique si les métadonnées du Profil personnalisé manquent', () => {
    renderDashboard({ profileDetails: [] }, 'fr');

    expect(
      screen.getByRole('heading', { level: 4, name: 'PROFIL_PERSONNALISE' }),
    ).toBeInTheDocument();
    expect(screen.getByText(GENERIC_DESCRIPTION.fr)).toBeInTheDocument();
  }, 15_000);

  it('ne signale l’absence d’espace que lorsqu’aucun Profil intégré ni personnalisé n’est détenu', () => {
    renderDashboard({ profiles: [], profileDetails: [] }, 'fr');

    expect(
      screen.getByText('Aucun espace n’est attribué à votre Compte utilisateur.'),
    ).toBeInTheDocument();
    expect(screen.queryAllByRole('article')).toHaveLength(0);
  }, 15_000);
});
