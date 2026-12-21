import { useCallback, useEffect, useRef, useState } from 'react';
import type { TranslationKey } from '../i18n/translations';
import type { Language } from '../i18n/translations';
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
  login: (language?: Language) => Promise<void>;
  logout: () => Promise<void>;
  checkSession: () => Promise<AuthenticatedUser | null>;
}

function sessionExpiredState(): SessionState {
  return { status: 'anonymous', sessionExpired: true };
}

async function restoreSession(auth: AuthClient): Promise<SessionState> {
  try {
    if (auth.isCallbackUrl()) {
      const user = await auth.completeLogin();
      window.history.replaceState({}, '', '/');
      return { status: 'authenticated', user };
    }
    const restored = await auth.restoreSession();
    if (restored.user !== null) {
      return { status: 'authenticated', user: restored.user };
    }
    return { status: 'anonymous', sessionExpired: restored.expired };
  } catch {
    return { status: 'error' };
  }
}

export function useAuthSession(auth: AuthClient): AuthSession {
  const [state, setState] = useState<SessionState>({ status: 'loading' });
  const [actionError, setActionError] = useState<TranslationKey | null>(null);
  const restoreRef = useRef<{ auth: AuthClient; promise: Promise<SessionState> } | null>(null);

  useEffect(() => {
    if (restoreRef.current?.auth !== auth) {
      restoreRef.current = { auth, promise: restoreSession(auth) };
    }
    let cancelled = false;
    void restoreRef.current.promise.then((nextState) => {
      if (!cancelled) {
        setState(nextState);
      }
    });
    return () => {
      cancelled = true;
    };
  }, [auth]);

  const checkSession = useCallback(async (): Promise<AuthenticatedUser | null> => {
    setActionError(null);
    try {
      const user = await auth.getCurrentUser();
      setState(user === null ? sessionExpiredState() : { status: 'authenticated', user });
      return user;
    } catch {
      setState(sessionExpiredState());
      return null;
    }
  }, [auth]);

  const activeUser = state.status === 'authenticated' ? state.user : null;

  useEffect(() => {
    const expiresAt = activeUser?.expiresAt ?? null;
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
  }, [checkSession, activeUser]);

  const login = useCallback(
    async (language: Language = 'fr') => {
      setActionError(null);
      try {
        await auth.login(language);
      } catch {
        setActionError('auth.loginStartError');
      }
    },
    [auth],
  );

  const logout = useCallback(async () => {
    setActionError(null);
    try {
      await auth.logout();
      setState({ status: 'anonymous', sessionExpired: false });
    } catch {
      setActionError('auth.logoutError');
      setState({ status: 'anonymous', sessionExpired: false });
    }
  }, [auth]);

  return { state, actionError, login, logout, checkSession };
}
