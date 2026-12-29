import { render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ProfileCode } from '../api/profile';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { makeProfile } from '../test/fixtures';
import type { UserProfile } from '../api/profile';
import { DashboardPage } from './DashboardPage';

function renderDashboard(
  profiles: ProfileCode[],
  language: 'fr' | 'ar' | 'en' = 'fr',
  profileOverrides: Partial<UserProfile> = {},
) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  const profile = makeProfile({ profiles, ...profileOverrides });
  return render(
    <PreferencesProvider>
      <DashboardPage profile={profile} />
    </PreferencesProvider>,
  );
}

beforeEach(() => {
  window.localStorage.clear();
  vi.useFakeTimers();
  vi.setSystemTime(new Date('2026-12-21T14:05:00Z'));
});

afterEach(() => {
  vi.useRealTimers();
});

describe('DashboardPage en français', () => {
  it('salue l’utilisateur et affiche la date et l’heure de Paris au format français', () => {
    renderDashboard(['ADMINISTRATEUR', 'ELEVE_ADHERENT']);

    expect(screen.getByRole('heading', { level: 2, name: 'Tableau de bord' })).toBeInTheDocument();
    expect(screen.getByText('Bonjour Marie')).toBeInTheDocument();
    expect(screen.getByText('Date du jour').nextElementSibling).toHaveTextContent('21/12/2026');
    expect(screen.getByText('Heure de Paris').nextElementSibling).toHaveTextContent('15:05');
  });

  it('affiche les Profils attribués et les espaces correspondants', () => {
    renderDashboard(['ADMINISTRATEUR', 'ELEVE_ADHERENT']);

    const profilesList = screen.getByRole('list', { name: 'Profils attribués' });
    expect(within(profilesList).getByText('Administrateur')).toBeInTheDocument();
    expect(within(profilesList).getByText('Élève / Adhérent')).toBeInTheDocument();

    expect(screen.getByRole('heading', { level: 4, name: 'Administration' })).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 4, name: 'Espace Élève / Adhérent' }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 4, name: 'Espace Intervenant' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 4, name: 'Suivi administratif' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 4, name: 'Espace Parent / Responsable légal' }),
    ).not.toBeInTheDocument();
  });

  it.each<[ProfileCode, string]>([
    ['PERSONNEL_ADMINISTRATIF', 'Suivi administratif'],
    ['INTERVENANT', 'Espace Intervenant'],
    ['ELEVE_ADHERENT', 'Espace Élève / Adhérent'],
    ['PARENT_RESPONSABLE_LEGAL', 'Espace Parent / Responsable légal'],
  ])('adapte le tableau de bord au Profil %s', (profile, expectedTitle) => {
    renderDashboard([profile]);

    expect(screen.getByRole('heading', { level: 4, name: expectedTitle })).toBeInTheDocument();
    expect(screen.getAllByRole('article')).toHaveLength(1);
  });

  it('cumule les espaces de plusieurs Profils sans doublon', () => {
    renderDashboard(['PARENT_RESPONSABLE_LEGAL', 'ADMINISTRATEUR', 'ADMINISTRATEUR']);

    expect(screen.getByRole('heading', { level: 4, name: 'Administration' })).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 4, name: 'Espace Parent / Responsable légal' }),
    ).toBeInTheDocument();
    expect(screen.getAllByRole('article')).toHaveLength(2);
  });

  it('conserve l’ordre canonique des sections intégrées quel que soit l’ordre des métadonnées', () => {
    renderDashboard(['PARENT_RESPONSABLE_LEGAL', 'ADMINISTRATEUR']);

    const headings = screen
      .getAllByRole('heading', { level: 4 })
      .map((heading) => heading.textContent);
    expect(headings).toEqual(['Administration', 'Espace Parent / Responsable légal']);
  });

  it('signale l’absence d’espace si aucun Profil n’est attribué', () => {
    renderDashboard([]);

    expect(
      screen.getByText('Aucun espace n’est attribué à votre Compte utilisateur.'),
    ).toBeInTheDocument();
    expect(screen.queryAllByRole('article')).toHaveLength(0);
  });
});

describe('DashboardPage en arabe', () => {
  it('bascule les textes en arabe, passe en RTL et conserve les formats français', () => {
    renderDashboard(['ADMINISTRATEUR', 'ELEVE_ADHERENT'], 'ar');

    const root = document.documentElement;
    expect(root.lang).toBe('ar');
    expect(root.dir).toBe('rtl');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Noto Sans Arabic');

    expect(screen.getByRole('heading', { level: 2, name: 'لوحة التحكم' })).toBeInTheDocument();
    expect(screen.getByText('مرحبًا Marie')).toBeInTheDocument();
    expect(screen.getByText('تاريخ اليوم').nextElementSibling).toHaveTextContent('21/12/2026');
    expect(screen.getByText('توقيت باريس').nextElementSibling).toHaveTextContent('15:05');
    expect(
      screen.getByRole('heading', { level: 4, name: 'مساحة التلميذ / المنخرط' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'الإدارة' })).toBeInTheDocument();
    expect(screen.getByText('مسؤول')).toBeInTheDocument();
    expect(screen.getByText('تلميذ / منخرط')).toBeInTheDocument();
  });
});

describe('DashboardPage avec métadonnées API', () => {
  it('affiche les libellés et couleurs des Profils issus de profileDetails en anglais', () => {
    renderDashboard(['ADMINISTRATEUR', 'ELEVE_ADHERENT'], 'en');

    const profilesList = screen.getByRole('list', { name: 'Assigned profiles' });
    const admin = within(profilesList).getByText('Administrator');
    expect(admin).toBeInTheDocument();
    expect(admin.closest('[data-slot="badge"]')?.className).toContain('text-primary');
    const eleve = within(profilesList).getByText('Student / Member');
    expect(eleve.closest('[data-slot="badge"]')?.className).toContain('text-success');
    expect(screen.getByRole('heading', { level: 4, name: 'Administration' })).toBeInTheDocument();
  }, 30_000);

  it('retombe sur les codes de Profils et dérive les sections quand profileDetails est vide', () => {
    renderDashboard(['ADMINISTRATEUR', 'ELEVE_ADHERENT'], 'fr', { profileDetails: [] });

    const profilesList = screen.getByRole('list', { name: 'Profils attribués' });
    expect(within(profilesList).getByText('ADMINISTRATEUR')).toBeInTheDocument();
    expect(within(profilesList).getByText('ELEVE_ADHERENT')).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'Administration' })).toBeInTheDocument();
  }, 30_000);

  it('affiche une carte générique pour un Profil personnalisé sans espace fonctionnel', () => {
    renderDashboard(['ADMINISTRATEUR'], 'fr', {
      profiles: ['ADMINISTRATEUR', 'PROFIL_PERSONNALISE'],
      profileDetails: [
        ...makeProfile().profileDetails.slice(0, 1),
        {
          code: 'PROFIL_PERSONNALISE',
          nameFr: 'Profil personnalisé',
          nameAr: 'ملف مخصص',
          nameEn: 'Custom profile',
          descriptionFr: null,
          descriptionAr: null,
          descriptionEn: null,
          color: 'neutral',
        },
      ],
    });

    expect(screen.getAllByRole('article')).toHaveLength(2);
    expect(screen.getByRole('heading', { level: 4, name: 'Administration' })).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 4, name: 'Profil personnalisé' }),
    ).toBeInTheDocument();
    expect(
      screen.getByText('Ce Profil personnalisé ouvre accès aux fonctionnalités autorisées.'),
    ).toBeInTheDocument();
  }, 30_000);
});
