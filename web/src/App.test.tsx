import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { App } from './App';
import type { AuthClient } from './auth/authClient';

function fakeAuth(overrides: Partial<AuthClient> = {}): AuthClient {
  return {
    isCallbackUrl: vi.fn().mockReturnValue(false),
    getCurrentUser: vi.fn().mockResolvedValue(null),
    login: vi.fn().mockResolvedValue(undefined),
    completeLogin: vi.fn().mockResolvedValue({
      email: 'invite@example.test',
      name: 'Invité',
    }),
    logout: vi.fn().mockResolvedValue(undefined),
    ...overrides,
  };
}

describe('App', () => {
  it('affiche le titre et le bouton de connexion sans session', async () => {
    render(<App auth={fakeAuth()} />);

    expect(screen.getByRole('heading', { level: 1, name: 'Unify' })).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Se connecter' })).toBeInTheDocument();
  });

  it('démarre la connexion OIDC au clic', async () => {
    const auth = fakeAuth();
    render(<App auth={auth} />);

    fireEvent.click(await screen.findByRole('button', { name: 'Se connecter' }));

    expect(auth.login).toHaveBeenCalledOnce();
  });

  it('affiche la session authentifiée et permet la déconnexion', async () => {
    const auth = fakeAuth({
      getCurrentUser: vi.fn().mockResolvedValue({
        email: 'utilisateur@example.test',
        name: 'Utilisateur',
      }),
    });
    render(<App auth={auth} />);

    expect(await screen.findByText(/utilisateur@example.test/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Se déconnecter' }));

    expect(auth.logout).toHaveBeenCalledOnce();
  });

  it('finalise la connexion sur l’URL de retour OIDC', async () => {
    const auth = fakeAuth({
      isCallbackUrl: vi.fn().mockReturnValue(true),
      completeLogin: vi.fn().mockResolvedValue({
        email: 'invite@example.test',
        name: 'Invité',
      }),
    });
    render(<App auth={auth} />);

    expect(await screen.findByText(/invite@example.test/)).toBeInTheDocument();
    expect(auth.completeLogin).toHaveBeenCalledOnce();
  });

  it('affiche une erreur si la connexion échoue', async () => {
    const auth = fakeAuth({
      getCurrentUser: vi.fn().mockRejectedValue(new Error('réseau')),
    });
    render(<App auth={auth} />);

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(/connexion a échoué/i);
    });
  });

  it('affiche une erreur si le démarrage de la connexion échoue', async () => {
    const auth = fakeAuth({
      login: vi.fn().mockRejectedValue(new Error('indisponible')),
    });
    render(<App auth={auth} />);

    fireEvent.click(await screen.findByRole('button', { name: 'Se connecter' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      /Impossible de démarrer la connexion/,
    );
  });

  it('affiche une erreur si la déconnexion échoue', async () => {
    const auth = fakeAuth({
      getCurrentUser: vi.fn().mockResolvedValue({
        email: 'utilisateur@example.test',
        name: 'Utilisateur',
      }),
      logout: vi.fn().mockRejectedValue(new Error('indisponible')),
    });
    render(<App auth={auth} />);

    fireEvent.click(await screen.findByRole('button', { name: 'Se déconnecter' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/Impossible de se déconnecter/);
  });
});
