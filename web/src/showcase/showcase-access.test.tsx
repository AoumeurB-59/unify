import { render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from '@/App';
import { makeAuth, makeProfileApi, makeProfile } from '@/test/fixtures';

beforeEach(() => {
  window.localStorage.clear();
  window.history.replaceState({}, '', '/design-system');
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
  delete document.documentElement.dataset.theme;
  document.documentElement.style.cssText = '';
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('accès à la vitrine', () => {
  it('rend la vitrine en développement sans déclencher la session', () => {
    const auth = makeAuth();
    render(<App auth={auth} />);

    expect(
      screen.getByRole('heading', { level: 2, name: 'Vitrine du design system' }),
    ).toBeInTheDocument();
    expect(auth.restoreSession).not.toHaveBeenCalled();
    expect(auth.getCurrentUser).not.toHaveBeenCalled();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
  });

  it('ne lie pas la vitrine depuis la navigation de l’espace authentifié', async () => {
    window.history.replaceState({}, '', '/');
    const auth = makeAuth({
      restoreSession: vi.fn().mockResolvedValue({
        user: {
          email: 'marie.dupont@example.test',
          name: 'Marie Dupont',
          accessToken: 'access-token',
          expiresAt: null,
        },
        expired: false,
      }),
    });
    render(<App auth={auth} profileApi={makeProfileApi(makeProfile())} />);

    await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });
    expect(screen.queryByRole('link', { name: /vitrine|design system/i })).not.toBeInTheDocument();
    expect(document.querySelector('a[href="/design-system"]')).toBeNull();
  });
}, 30_000);
