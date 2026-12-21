import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { ProfileApiError, type ProfileApi } from './api/profile';
import type { AuthClient, AuthenticatedUser } from './auth/authClient';
import { LANGUAGE_STORAGE_KEY } from './i18n/translations';
import { THEME_STORAGE_KEY } from './preferences/theme';
import {
  TEST_PROFILE,
  TEST_USER,
  makeAuth,
  makeProfile,
  makeProfileApi,
  makeUser,
} from './test/fixtures';

function renderApp(auth: AuthClient = makeAuth(), profileApi: ProfileApi = makeProfileApi()) {
  return render(<App auth={auth} profileApi={profileApi} />);
}

function authenticatedAuth(overrides: Partial<AuthClient> = {}): AuthClient {
  return makeAuth({
    getCurrentUser: vi.fn<AuthClient['getCurrentUser']>().mockResolvedValue(TEST_USER),
    ...overrides,
  });
}

function mockSystemDark() {
  vi.spyOn(window, 'matchMedia').mockImplementation(
    (query: string) =>
      ({
        matches: query === '(prefers-color-scheme: dark)',
        media: query,
        onchange: null,
        addEventListener: vi.fn(),
        removeEventListener: vi.fn(),
        dispatchEvent: vi.fn(() => false),
      }) as unknown as MediaQueryList,
  );
}

beforeEach(() => {
  window.localStorage.clear();
  window.history.replaceState({}, '', '/');
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
  delete document.documentElement.dataset.theme;
  document.documentElement.style.cssText = '';
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.useRealTimers();
});

describe('authentification et session', () => {
  it('affiche l’accueil anonyme, charge la session puis démarre la connexion OIDC', async () => {
    let resolveUser: (user: AuthenticatedUser | null) => void = () => undefined;
    const pending = new Promise<AuthenticatedUser | null>((resolve) => {
      resolveUser = resolve;
    });
    const auth = makeAuth({
      getCurrentUser: vi.fn<AuthClient['getCurrentUser']>().mockReturnValue(pending),
    });
    renderApp(auth);

    expect(screen.getByRole('heading', { level: 1, name: 'Unify' })).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');

    await act(async () => {
      resolveUser(null);
      await pending;
    });

    const loginButton = await screen.findByRole('button', { name: 'Se connecter' });
    expect(screen.getByText('Gestion associative — espace sécurisé.')).toBeInTheDocument();
    fireEvent.click(loginButton);

    expect(auth.login).toHaveBeenCalledOnce();
  });

  it('finalise la connexion sur l’URL de retour OIDC puis revient au tableau de bord', async () => {
    window.history.replaceState({}, '', '/auth/callback');
    const auth = makeAuth({
      isCallbackUrl: vi.fn(() => true),
      completeLogin: vi.fn<AuthClient['completeLogin']>().mockResolvedValue(TEST_USER),
    });
    renderApp(auth);

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    expect(auth.completeLogin).toHaveBeenCalledOnce();
    expect(auth.getCurrentUser).not.toHaveBeenCalled();
    expect(window.location.pathname).toBe('/');
  });

  it('affiche une erreur si la restauration de session échoue et permet de réessayer', async () => {
    const auth = makeAuth({
      getCurrentUser: vi.fn<AuthClient['getCurrentUser']>().mockRejectedValue(new Error('réseau')),
    });
    renderApp(auth);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'La connexion a échoué. Veuillez réessayer.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Se connecter' }));
    expect(auth.login).toHaveBeenCalledOnce();
  });

  it('affiche une erreur si le démarrage de la connexion échoue', async () => {
    const auth = makeAuth({
      login: vi.fn<AuthClient['login']>().mockRejectedValue(new Error('indisponible')),
    });
    renderApp(auth);

    fireEvent.click(await screen.findByRole('button', { name: 'Se connecter' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de démarrer la connexion.',
    );
  });

  it('affiche l’espace authentifié et ferme la session à la déconnexion', async () => {
    const auth = authenticatedAuth();
    renderApp(auth);

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    expect(screen.getByText('Bonjour Marie')).toBeInTheDocument();
    expect(screen.getByText('Marie Dupont')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Se déconnecter' }));

    await waitFor(() => {
      expect(auth.logout).toHaveBeenCalledOnce();
    });
    expect(await screen.findByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
  });

  it('signale un échec de déconnexion sans quitter l’espace', async () => {
    const auth = authenticatedAuth({
      logout: vi.fn<AuthClient['logout']>().mockRejectedValue(new Error('indisponible')),
    });
    renderApp(auth);
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });

    fireEvent.click(screen.getByRole('button', { name: 'Se déconnecter' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Impossible de se déconnecter.');
    expect(screen.getByRole('heading', { level: 2, name: 'Tableau de bord' })).toBeInTheDocument();
  });
});

describe('expiration et renouvellement de session', () => {
  it('signale l’expiration lorsque le renouvellement silencieux ne retrouve pas de session', async () => {
    const getCurrentUser = vi
      .fn<AuthClient['getCurrentUser']>()
      .mockResolvedValueOnce(makeUser({ expiresAt: Date.now() + 300 }))
      .mockResolvedValueOnce(null);
    renderApp(makeAuth({ getCurrentUser }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Votre session a expiré. Veuillez vous reconnecter.',
    );
    expect(getCurrentUser).toHaveBeenCalledTimes(2);
    expect(screen.getByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
  });

  it('remplace la session expirée par une session renouvelée et recharge le profil', async () => {
    const renewed = makeUser({
      name: 'Marie Renouvelée',
      accessToken: 'jeton-2',
      expiresAt: null,
    });
    const getCurrentUser = vi
      .fn<AuthClient['getCurrentUser']>()
      .mockResolvedValueOnce(makeUser({ expiresAt: Date.now() + 300 }))
      .mockResolvedValueOnce(renewed);
    const getMyProfile = vi.fn<ProfileApi['getMyProfile']>().mockResolvedValue(TEST_PROFILE);
    renderApp(makeAuth({ getCurrentUser }), { getMyProfile });

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    expect(await screen.findByText('Marie Renouvelée')).toBeInTheDocument();
    expect(getMyProfile).toHaveBeenNthCalledWith(1, TEST_USER.accessToken);
    expect(getMyProfile).toHaveBeenNthCalledWith(2, 'jeton-2');
  });

  it('signale l’expiration si la vérification de session échoue', async () => {
    const getCurrentUser = vi
      .fn<AuthClient['getCurrentUser']>()
      .mockResolvedValueOnce(makeUser({ expiresAt: Date.now() + 300 }))
      .mockRejectedValueOnce(new Error('Keycloak indisponible'));
    renderApp(makeAuth({ getCurrentUser }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/session a expiré/);
  });

  it('renouvelle la session après une réponse 401 de l’API', async () => {
    const renewed = makeUser({ accessToken: 'jeton-2', expiresAt: null });
    const getCurrentUser = vi
      .fn<AuthClient['getCurrentUser']>()
      .mockResolvedValueOnce(TEST_USER)
      .mockResolvedValueOnce(renewed);
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValueOnce(new ProfileApiError(401, 'HTTP 401'))
      .mockResolvedValueOnce(TEST_PROFILE);
    renderApp(makeAuth({ getCurrentUser }), { getMyProfile });

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    expect(getMyProfile).toHaveBeenNthCalledWith(2, 'jeton-2');
  });
});

describe('profil et navigation', () => {
  it('navigue entre le tableau de bord et la page profil', async () => {
    renderApp(authenticatedAuth());
    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });

    fireEvent.click(screen.getByRole('link', { name: 'Profil' }));

    expect(window.location.pathname).toBe('/profil');
    expect(screen.getByRole('heading', { level: 2, name: 'Mon profil' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Profil' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByText('Dupont')).toBeInTheDocument();
    expect(screen.getByText('marie.dupont@example.test')).toBeInTheDocument();
    expect(screen.getByText('12/05/1990')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('link', { name: 'Tableau de bord' }));

    expect(window.location.pathname).toBe('/');
    expect(screen.getByRole('heading', { level: 2, name: 'Tableau de bord' })).toBeInTheDocument();
  });

  it('réessaie le chargement du profil après une erreur réseau', async () => {
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValueOnce(new Error('réseau'))
      .mockResolvedValueOnce(makeProfile());
    renderApp(authenticatedAuth(), { getMyProfile });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger votre profil.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    expect(getMyProfile).toHaveBeenCalledTimes(2);
  });

  it('affiche un message dédié lorsque le compte est désactivé', async () => {
    const getMyProfile = vi
      .fn<ProfileApi['getMyProfile']>()
      .mockRejectedValue(new ProfileApiError(403, 'HTTP 403'));
    renderApp(authenticatedAuth(), { getMyProfile });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      /Votre compte est désactivé ou introuvable/,
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  });
});

describe('langue, direction et thème', () => {
  it('bascule toute l’interface en arabe RTL et conserve le choix d’une session à l’autre', async () => {
    const { unmount } = renderApp();
    expect(document.documentElement.lang).toBe('fr');
    expect(document.documentElement.dir).toBe('ltr');

    fireEvent.change(await screen.findByLabelText('Langue'), { target: { value: 'ar' } });

    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Noto Sans Arabic',
    );
    expect(screen.getByRole('button', { name: 'تسجيل الدخول' })).toBeInTheDocument();
    expect(screen.getByText('إدارة الجمعية — مساحة آمنة.')).toBeInTheDocument();
    expect(screen.getByLabelText('اللغة')).toHaveValue('ar');
    expect(window.localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('ar');

    unmount();
    renderApp();

    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(await screen.findByRole('button', { name: 'تسجيل الدخول' })).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('اللغة'), { target: { value: 'fr' } });
    expect(document.documentElement.lang).toBe('fr');
    expect(document.documentElement.dir).toBe('ltr');
    expect(screen.getByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
  });

  it('affiche les écrans authentifiés en arabe avec les formats français préservés', async () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    renderApp(authenticatedAuth());

    expect(
      await screen.findByRole('heading', { level: 2, name: 'لوحة التحكم' }),
    ).toBeInTheDocument();
    expect(document.documentElement.dir).toBe('rtl');
    expect(screen.getByText('مسؤول')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('link', { name: 'الملف الشخصي' }));

    expect(screen.getByRole('heading', { level: 2, name: 'ملفي الشخصي' })).toBeInTheDocument();
    expect(screen.getByText('12/05/1990')).toBeInTheDocument();
    expect(screen.getByText('marie.dupont@example.test')).toBeInTheDocument();
  });

  it('suit le thème système par défaut, bascule clair/sombre et conserve la préférence', async () => {
    mockSystemDark();
    const { unmount } = renderApp();

    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(document.documentElement.style.colorScheme).toBe('dark');

    fireEvent.click(await screen.findByRole('button', { name: 'Passer au thème clair' }));

    expect(document.documentElement.dataset.theme).toBe('light');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');
    expect(screen.getByRole('button', { name: 'Passer au thème sombre' })).toBeInTheDocument();

    unmount();
    renderApp();

    expect(document.documentElement.dataset.theme).toBe('light');
    expect(screen.getByRole('button', { name: 'Passer au thème sombre' })).toBeInTheDocument();
  });
});

describe('accessibilité de base', () => {
  it('fournit des repères, un lien d’évitement et des contrôles étiquetés et focalisables', async () => {
    renderApp();

    const skipLink = screen.getByRole('link', { name: 'Aller au contenu principal' });
    expect(skipLink).toHaveAttribute('href', '#contenu');
    expect(screen.getByRole('banner')).toBeInTheDocument();
    expect(screen.getByRole('main')).toHaveAttribute('id', 'contenu');

    const languageSelect = screen.getByLabelText('Langue');
    languageSelect.focus();
    expect(languageSelect).toHaveFocus();

    const themeButton = screen.getByRole('button', { name: 'Passer au thème sombre' });
    themeButton.focus();
    expect(themeButton).toHaveFocus();

    const loginButton = await screen.findByRole('button', { name: 'Se connecter' });
    loginButton.focus();
    expect(loginButton).toHaveFocus();
  });

  it('expose une navigation étiquetée avec la page courante et des boutons natifs', async () => {
    renderApp(authenticatedAuth());

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    const nav = screen.getByRole('navigation', { name: 'Navigation principale' });
    expect(within(nav).getByRole('link', { name: 'Tableau de bord' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(within(nav).getByRole('link', { name: 'Profil' })).not.toHaveAttribute('aria-current');

    const logoutButton = screen.getByRole('button', { name: 'Se déconnecter' });
    logoutButton.focus();
    expect(logoutButton).toHaveFocus();
  });
});
