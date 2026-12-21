import { useEffect, useState } from 'react';
import { ProfileApiError, type ProfileApi, type UserProfile } from '../api/profile';
import type { AuthenticatedUser } from '../auth/authClient';
import { useI18n } from '../i18n/I18nProvider';
import { DashboardPage } from '../pages/DashboardPage';
import { ProfilePage } from '../pages/ProfilePage';
import type { AppRoute } from '../routing';

type ProfileState =
  | { status: 'loading' }
  | { status: 'ready'; profile: UserProfile }
  | { status: 'error'; reason: 'network' | 'inactive' };

type ProfileErrorReason = 'unauthorized' | 'inactive' | 'network';

function classifyProfileError(error: unknown): ProfileErrorReason {
  if (error instanceof ProfileApiError) {
    if (error.status === 401) {
      return 'unauthorized';
    }
    if (error.status === 403 || error.status === 404) {
      return 'inactive';
    }
  }
  return 'network';
}

interface AuthenticatedSpaceProps {
  user: AuthenticatedUser;
  profileApi: ProfileApi;
  route: AppRoute;
  onSessionCheck: () => Promise<void>;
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

  useEffect(() => {
    let cancelled = false;

    async function loadProfile() {
      try {
        const profile = await profileApi.getMyProfile(user.accessToken);
        if (!cancelled) {
          setState({ status: 'ready', profile });
        }
      } catch (error) {
        if (cancelled) {
          return;
        }
        const reason = classifyProfileError(error);
        if (reason === 'unauthorized') {
          void onSessionCheck();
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
      <section className="status-panel" role="alert">
        <p>{t(state.reason === 'inactive' ? 'profile.accountInactive' : 'profile.loadError')}</p>
        {state.reason === 'network' && (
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
