import { useCallback, useEffect, useState } from 'react';
import type { TranslationKey } from '../i18n/translations';
import type { AuthClient, AuthenticatedUser } from './authClient';

const MAX_TIMEOUT_MS = 2_147_483_647;

export type SessionState =
  | { status: 'loading' }
  | { status: 'anonymous'; sessionExpired: boolean }
  | { status: 'authenticated'; user: AuthenticatedUser }
  | { status: 'error' };

export interface AuthSession {
  state: SessionState;
  actionError: TranslationKey | null;
  login: () => Promise<void>;
  logout: () => Promise<void>;
  checkSession: () => Promise<void>;
}

function sessionExpiredState(): SessionState {
  return { status: 'anonymous', sessionExpired: true };
}

function stateForUser(user: AuthenticatedUser | null): SessionState {
  return user === null
    ? { status: 'anonymous', sessionExpired: false }
    : { status: 'authenticated', user };
}

export function useAuthSession(auth: AuthClient): AuthSession {
  const [state, setState] = useState<SessionState>({ status: 'loading' });
  const [actionError, setActionError] = useState<TranslationKey | null>(null);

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
          setState(stateForUser(user));
        }
      } catch {
        if (!cancelled) {
          setState({ status: 'error' });
        }
      }
    }

    void restoreSession();
    return () => {
      cancelled = true;
    };
  }, [auth]);

  const checkSession = useCallback(async () => {
    setActionError(null);
    try {
      const user = await auth.getCurrentUser();
      setState(user === null ? sessionExpiredState() : { status: 'authenticated', user });
    } catch {
      setState(sessionExpiredState());
    }
  }, [auth]);

  const activeUser = state.status === 'authenticated' ? state.user : null;
  const expiresAt = activeUser === null ? null : activeUser.expiresAt;

  useEffect(() => {
    if (expiresAt === null) {
      return;
    }
    const delay = Math.max(0, expiresAt - Date.now());
    const timer = window.setTimeout(
      () => {
        void checkSession();
      },
      Math.min(delay, MAX_TIMEOUT_MS),
    );
    return () => {
      window.clearTimeout(timer);
    };
  }, [checkSession, expiresAt]);

  const login = useCallback(async () => {
    setActionError(null);
    try {
      await auth.login();
    } catch {
      setActionError('auth.loginStartError');
    }
  }, [auth]);

  const logout = useCallback(async () => {
    setActionError(null);
    try {
      await auth.logout();
      setState({ status: 'anonymous', sessionExpired: false });
    } catch {
      setActionError('auth.logoutError');
    }
  }, [auth]);

  return { state, actionError, login, logout, checkSession };
}
