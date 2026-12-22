import { render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { LoginHistoryApi } from '../api/loginHistory';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import {
  makeLoginHistoryApi,
  makeLoginHistoryEntry,
  makeLoginHistoryPage,
  makeProfile,
} from '../test/fixtures';
import { ProfilePage } from './ProfilePage';

const ACCESS_TOKEN = 'jeton-test';

function renderProfile(language: 'fr' | 'ar' = 'fr', api: LoginHistoryApi = makeLoginHistoryApi()) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <ProfilePage profile={makeProfile()} loginHistoryApi={api} accessToken={ACCESS_TOKEN} />
    </PreferencesProvider>,
  );
  return { api };
}

beforeEach(() => {
  window.localStorage.clear();
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2026-12-21T14:05:00Z'));
});

afterEach(() => {
  vi.useRealTimers();
});

describe('ProfilePage en français', () => {
  it('affiche l’identité, l’e-mail et les Profils attribués', async () => {
    renderProfile();

    await screen.findByRole('table', { name: 'Historique de mes connexions' });
    expect(screen.getByRole('heading', { level: 2, name: 'Mon profil' })).toBeInTheDocument();
    const identity = screen.getByRole('region', { name: 'Identité' });
    expect(within(identity).getByText('Nom').nextElementSibling).toHaveTextContent('Dupont');
    expect(within(identity).getByText('Prénom').nextElementSibling).toHaveTextContent('Marie');
    expect(within(identity).getByText('Date de naissance').nextElementSibling).toHaveTextContent(
      '12/05/1990',
    );
    expect(within(identity).getByText('E-mail').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );

    const profiles = screen.getByRole('region', { name: 'Profils attribués' });
    const items = within(profiles).getAllByRole('listitem');
    expect(items.map((item) => item.textContent)).toEqual(['Administrateur', 'Élève / Adhérent']);
  });

  it('présente les formats régionaux français', async () => {
    renderProfile();

    await screen.findByRole('table', { name: 'Historique de mes connexions' });
    const regional = screen.getByRole('region', { name: 'Formats régionaux' });
    expect(within(regional).getByText('Date').nextElementSibling).toHaveTextContent('21/12/2026');
    expect(within(regional).getByText('Heure (24 h)').nextElementSibling).toHaveTextContent(
      '15:05',
    );
    expect(
      within(regional).getByText('Exemple de montant (EUR)').nextElementSibling,
    ).toHaveTextContent('1 234,56 €');
    expect(within(regional).getByText('Fuseau horaire').nextElementSibling).toHaveTextContent(
      'Europe/Paris',
    );
    expect(
      within(regional).getByText(/restent français quelle que soit la langue/i),
    ).toBeInTheDocument();
  });

  it('affiche l’historique de ses propres connexions', async () => {
    const listMyLoginHistory = vi.fn<LoginHistoryApi['listMyLoginHistory']>().mockResolvedValue(
      makeLoginHistoryPage({
        items: [
          makeLoginHistoryEntry({
            id: 'entree-1',
            occurredAt: '2026-12-21T10:15:30.000Z',
            eventType: 'LOGIN_SUCCEEDED',
          }),
        ],
        totalElements: 1,
      }),
    );
    renderProfile('fr', makeLoginHistoryApi({ listMyLoginHistory }));

    const history = await screen.findByRole('region', {
      name: 'Historique de mes connexions',
    });
    expect(listMyLoginHistory).toHaveBeenCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });
    const table = within(history).getByRole('table', {
      name: 'Historique de mes connexions',
    });
    expect(within(table).getByText('Connexion réussie')).toBeInTheDocument();
    expect(within(table).getByText('21/12/2026 11:15')).toBeInTheDocument();
  });
});

describe('ProfilePage en arabe', () => {
  it('affiche les libellés arabes en RTL tout en gardant les valeurs et formats français', async () => {
    renderProfile('ar');

    await screen.findByRole('table', { name: 'سجل اتصالاتي' });
    const root = document.documentElement;
    expect(root.lang).toBe('ar');
    expect(root.dir).toBe('rtl');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Noto Sans Arabic');

    expect(screen.getByRole('heading', { level: 2, name: 'ملفي الشخصي' })).toBeInTheDocument();
    const identity = screen.getByRole('region', { name: 'الهوية' });
    expect(within(identity).getByText('اللقب').nextElementSibling).toHaveTextContent('Dupont');
    expect(within(identity).getByText('الاسم الشخصي').nextElementSibling).toHaveTextContent(
      'Marie',
    );
    expect(within(identity).getByText('تاريخ الميلاد').nextElementSibling).toHaveTextContent(
      '12/05/1990',
    );
    expect(within(identity).getByText('البريد الإلكتروني').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );

    const profiles = screen.getByRole('region', { name: 'الملفات الشخصية الممنوحة' });
    const items = within(profiles).getAllByRole('listitem');
    expect(items.map((item) => item.textContent)).toEqual(['مسؤول', 'تلميذ / منخرط']);

    const regional = screen.getByRole('region', { name: 'التنسيقات الإقليمية' });
    expect(within(regional).getByText('التاريخ').nextElementSibling).toHaveTextContent(
      '21/12/2026',
    );
    expect(within(regional).getByText('الوقت (24 ساعة)').nextElementSibling).toHaveTextContent(
      '15:05',
    );
    expect(within(regional).getByText('مثال مبلغ (EUR)').nextElementSibling).toHaveTextContent(
      '1 234,56 €',
    );
    expect(within(regional).getByText('المنطقة الزمنية').nextElementSibling).toHaveTextContent(
      'Europe/Paris',
    );

    const history = screen.getByRole('region', { name: 'سجل اتصالاتي' });
    const historyTable = within(history).getByRole('table', { name: 'سجل اتصالاتي' });
    expect(within(historyTable).getByRole('columnheader', { name: 'التاريخ' })).toBeInTheDocument();
    expect(within(historyTable).getByText('نجاح تسجيل الدخول')).toBeInTheDocument();
  });
});
