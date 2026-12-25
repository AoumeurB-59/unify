import userEvent from '@testing-library/user-event';
import { act, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  LoginHistoryApiError,
  type LoginHistoryApi,
  type LoginHistoryPage,
} from '../api/loginHistory';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { makeLoginHistoryApi, makeLoginHistoryEntry, makeLoginHistoryPage } from '../test/fixtures';
import { LoginHistorySection } from './LoginHistorySection';

const ACCESS_TOKEN = 'jeton-test';

interface RenderOptions {
  api?: LoginHistoryApi;
  language?: 'fr' | 'ar';
}

function renderHistory({ api = makeLoginHistoryApi(), language = 'fr' }: RenderOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <LoginHistorySection loginHistoryApi={api} accessToken={ACCESS_TOKEN} />
    </PreferencesProvider>,
  );
  return { api };
}

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('LoginHistorySection en français', () => {
  it('affiche l’état de chargement puis l’historique de ses propres connexions', async () => {
    let resolvePage: (page: LoginHistoryPage) => void = () => undefined;
    const pending = new Promise<LoginHistoryPage>((resolve) => {
      resolvePage = resolve;
    });
    const listMyLoginHistory = vi
      .fn<LoginHistoryApi['listMyLoginHistory']>()
      .mockReturnValue(pending);
    renderHistory({ api: makeLoginHistoryApi({ listMyLoginHistory }) });

    expect(
      screen.getByRole('heading', { level: 3, name: 'Historique de mes connexions' }),
    ).toBeInTheDocument();
    expect(screen.getByText('Chargement de l’historique des connexions…')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveAccessibleName(
      'Chargement de l’historique des connexions…',
    );
    expect(screen.getByRole('status')).toHaveAttribute('aria-busy', 'true');
    expect(listMyLoginHistory).toHaveBeenCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });

    await act(async () => {
      resolvePage(
        makeLoginHistoryPage({
          items: [
            makeLoginHistoryEntry({
              id: 'entree-1',
              occurredAt: '2026-12-21T10:15:30.000Z',
              eventType: 'LOGIN_SUCCEEDED',
            }),
            makeLoginHistoryEntry({
              id: 'entree-2',
              occurredAt: '2026-12-20T08:00:00.000Z',
              eventType: 'LOGIN_FAILED',
            }),
          ],
          totalElements: 2,
        }),
      );
      await pending;
    });

    const table = await screen.findByRole('table', { name: 'Historique de mes connexions' });
    expect(within(table).getByRole('columnheader', { name: 'Date' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'Événement' })).toBeInTheDocument();
    const succeededRow = within(table).getByRole('row', { name: /Connexion réussie/ });
    expect(within(succeededRow).getByText('21/12/2026 11:15')).toBeInTheDocument();
    const failedRow = within(table).getByRole('row', { name: /Connexion échouée/ });
    expect(within(failedRow).getByText('20/12/2026 09:00')).toBeInTheDocument();
    expect(screen.getByText('Page 1 sur 1 — 2 événements')).toBeInTheDocument();
  });

  it('pagine l’historique et désactive les bornes atteintes', async () => {
    const user = userEvent.setup();
    const firstPage = makeLoginHistoryPage({
      page: 0,
      totalElements: 2,
      totalPages: 2,
    });
    const secondPage = makeLoginHistoryPage({
      items: [
        makeLoginHistoryEntry({
          id: 'entree-2',
          occurredAt: '2026-12-20T08:00:00.000Z',
          eventType: 'MFA_ENABLED',
        }),
      ],
      page: 1,
      totalElements: 2,
      totalPages: 2,
    });
    const listMyLoginHistory = vi
      .fn<LoginHistoryApi['listMyLoginHistory']>()
      .mockImplementation((_, params) =>
        Promise.resolve(params?.page === 1 ? secondPage : firstPage),
      );
    renderHistory({ api: makeLoginHistoryApi({ listMyLoginHistory }) });

    await screen.findByRole('table', { name: 'Historique de mes connexions' });
    expect(screen.getByRole('button', { name: 'Page précédente' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Page suivante' })).toBeEnabled();

    await user.click(screen.getByRole('button', { name: 'Page suivante' }));

    expect(await screen.findByText('MFA activée')).toBeInTheDocument();
    expect(listMyLoginHistory).toHaveBeenLastCalledWith(ACCESS_TOKEN, { page: 1, size: 20 });
    expect(screen.getByRole('button', { name: 'Page suivante' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Page précédente' }));

    expect(await screen.findByText('Connexion réussie')).toBeInTheDocument();
    expect(listMyLoginHistory).toHaveBeenLastCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });
  });

  it('signale un historique vide', async () => {
    const listMyLoginHistory = vi
      .fn<LoginHistoryApi['listMyLoginHistory']>()
      .mockResolvedValue(makeLoginHistoryPage({ items: [], totalElements: 0, totalPages: 0 }));
    renderHistory({ api: makeLoginHistoryApi({ listMyLoginHistory }) });

    expect(await screen.findByText('Aucune connexion enregistrée.')).toBeInTheDocument();
    expect(
      screen.queryByRole('table', { name: 'Historique de mes connexions' }),
    ).not.toBeInTheDocument();
  });

  it('propose de réessayer après une erreur passagère', async () => {
    const user = userEvent.setup();
    const listMyLoginHistory = vi
      .fn<LoginHistoryApi['listMyLoginHistory']>()
      .mockRejectedValueOnce(new Error('réseau'))
      .mockResolvedValueOnce(makeLoginHistoryPage());
    renderHistory({ api: makeLoginHistoryApi({ listMyLoginHistory }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger l’historique de vos connexions.',
    );
    await user.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(await screen.findByText('Connexion réussie')).toBeInTheDocument();
    expect(listMyLoginHistory).toHaveBeenCalledTimes(2);
  });

  it('signale un compte désactivé sans proposer de nouvel essai sur une réponse 403', async () => {
    const listMyLoginHistory = vi
      .fn<LoginHistoryApi['listMyLoginHistory']>()
      .mockRejectedValue(new LoginHistoryApiError(403, 'ACCESS_DENIED'));
    renderHistory({ api: makeLoginHistoryApi({ listMyLoginHistory }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Votre Compte utilisateur est désactivé ou introuvable',
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  });
});

describe('LoginHistorySection en arabe', () => {
  it('affiche les libellés arabes en RTL et conserve les formats français', async () => {
    renderHistory({ language: 'ar' });

    expect(
      await screen.findByRole('heading', { level: 3, name: 'سجل اتصالاتي' }),
    ).toBeInTheDocument();
    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Noto Sans Arabic',
    );

    const table = await screen.findByRole('table', { name: 'سجل اتصالاتي' });
    expect(within(table).getByRole('columnheader', { name: 'التاريخ' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'الحدث' })).toBeInTheDocument();
    expect(within(table).getByText('نجاح تسجيل الدخول')).toBeInTheDocument();
    expect(within(table).getByText('21/12/2026 11:15')).toBeInTheDocument();
    expect(screen.getByText('الصفحة 1 من 1 — 1 أحداث')).toBeInTheDocument();
  });
});
