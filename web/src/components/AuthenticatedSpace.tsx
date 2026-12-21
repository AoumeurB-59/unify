import { useEffect, useRef, useState } from 'react';
import { ProfileApiError, type ProfileApi, type UserProfile } from '../api/profile';
import type { AuthenticatedUser } from '../auth/authClient';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';
import { DashboardPage } from '../pages/DashboardPage';
import { ProfilePage } from '../pages/ProfilePage';
import type { AppRoute } from '../routing';

type ProfileErrorReason = 'session' | 'inactive' | 'retryable';

type ProfileState =
  | { status: 'loading' }
  | { status: 'ready'; profile: UserProfile }
  | { status: 'error'; reason: ProfileErrorReason };

type UnauthorizedOutcome = 'unauthorized';

function classifyProfileError(error: unknown): UnauthorizedOutcome | ProfileErrorReason {
  if (error instanceof ProfileApiError) {
    if (error.status === 401) {
      return 'unauthorized';
    }
    if (error.status === 403 || error.status === 404) {
      return 'inactive';
    }
  }
  return 'retryable';
}

function errorMessageKey(reason: ProfileErrorReason): TranslationKey {
  if (reason === 'session') {
    return 'auth.sessionExpired';
  }
  return reason === 'inactive' ? 'profile.accountInactive' : 'profile.loadError';
}

interface AuthenticatedSpaceProps {
  user: AuthenticatedUser;
  profileApi: ProfileApi;
  route: AppRoute;
  onSessionCheck: () => Promise<AuthenticatedUser | null>;
}

export function AuthenticatedSpace({
  user,
  profileApi,
  route,
  onSessionCheck,
}: AuthenticatedSpaceProps) {
  const { t } = useI18n();
  const [state, setState] = useState<ProfileState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);
  const authRetryAttempted = useRef(false);

  useEffect(() => {
    let cancelled = false;

    async function handleUnauthorized(): Promise<void> {
      if (authRetryAttempted.current) {
        setState({ status: 'error', reason: 'session' });
        return;
      }
      authRetryAttempted.current = true;
      const refreshed = await onSessionCheck();
      if (cancelled || refreshed === null) {
        return;
      }
      if (refreshed.accessToken === user.accessToken) {
        setState({ status: 'error', reason: 'session' });
      }
    }

    async function loadProfile() {
      try {
        const profile = await profileApi.getMyProfile(user.accessToken);
        authRetryAttempted.current = false;
        if (!cancelled) {
          setState({ status: 'ready', profile });
        }
      } catch (error) {
        if (cancelled) {
          return;
        }
        const reason = classifyProfileError(error);
        if (reason === 'unauthorized') {
          await handleUnauthorized();
          return;
        }
        setState({ status: 'error', reason });
      }
    }

    void loadProfile();
    return () => {
      cancelled = true;
    };
  }, [attempt, onSessionCheck, profileApi, user.accessToken]);

  function handleRetry() {
    setState({ status: 'loading' });
    setAttempt((value) => value + 1);
  }

  if (state.status === 'loading') {
    return (
      <p role="status" className="muted">
        {t('dashboard.loading')}
      </p>
    );
  }

  if (state.status === 'error') {
    return (
      <section className="status-panel">
        <p role="alert">{t(errorMessageKey(state.reason))}</p>
        {state.reason === 'retryable' && (
          <button type="button" className="button" onClick={handleRetry}>
            {t('profile.retry')}
          </button>
        )}
      </section>
    );
  }

  return route === 'profile' ? (
    <ProfilePage profile={state.profile} />
  ) : (
    <DashboardPage profile={state.profile} />
  );
}
