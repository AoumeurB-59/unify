import { useEffect, useState } from 'react';
import { oidcAuthClient, type AuthClient, type AuthenticatedUser } from './auth/authClient';

interface AppProps {
  auth?: AuthClient;
}

type AuthState =
  | { status: 'loading' }
  | { status: 'anonymous' }
  | { status: 'authenticated'; user: AuthenticatedUser }
  | { status: 'error'; message: string };

export function App({ auth = oidcAuthClient }: AppProps) {
  const [state, setState] = useState<AuthState>({ status: 'loading' });
  const [actionError, setActionError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;

    async function restoreSession() {
      try {
        const fromCallback = auth.isCallbackUrl();
        const user = fromCallback ? await auth.completeLogin() : await auth.getCurrentUser();
        if (fromCallback) {
          window.history.replaceState({}, '', '/');
        }
        if (!cancelled) {
          setState(user === null ? { status: 'anonymous' } : { status: 'authenticated', user });
        }
      } catch {
        if (!cancelled) {
          setState({
            status: 'error',
            message: 'La connexion a échoué. Veuillez réessayer.',
          });
        }
      }
    }

    void restoreSession();
    return () => {
      cancelled = true;
    };
  }, [auth]);

  async function runAuthAction(action: () => Promise<void>, errorMessage: string) {
    setActionError(null);
    try {
      await action();
    } catch {
      setActionError(errorMessage);
    }
  }

  return (
    <main className="app">
      <h1>Unify</h1>
      <p>Gestion associative — espace sécurisé.</p>

      {state.status === 'loading' && <p>Chargement…</p>}

      {state.status === 'anonymous' && (
        <button
          type="button"
          onClick={() =>
            void runAuthAction(() => auth.login(), 'Impossible de démarrer la connexion.')
          }
        >
          Se connecter
        </button>
      )}

      {state.status === 'authenticated' && (
        <section aria-label="Session">
          <p>Connecté en tant que {state.user.email}</p>
          <button
            type="button"
            onClick={() => void runAuthAction(() => auth.logout(), 'Impossible de se déconnecter.')}
          >
            Se déconnecter
          </button>
        </section>
      )}

      {state.status === 'error' && <p role="alert">{state.message}</p>}

      {actionError !== null && <p role="alert">{actionError}</p>}
    </main>
  );
}
