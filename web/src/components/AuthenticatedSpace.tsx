import { useEffect, useRef, useState } from 'react';
import type { PermissionMatrixApi } from '../api/permissions';
import type { PersonApi } from '../api/persons';
import { ProfileApiError, type ProfileApi, type UserProfile } from '../api/profile';
import type { AuthenticatedUser } from '../auth/authClient';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';
import { DashboardPage } from '../pages/DashboardPage';
import { PermissionsMatrixPage } from '../pages/PermissionsMatrixPage';
import { PersonCreatePage } from '../pages/PersonCreatePage';
import { PersonDetailPage } from '../pages/PersonDetailPage';
import { PersonsPage } from '../pages/PersonsPage';
import { ProfilePage } from '../pages/ProfilePage';
import { isPermissionsRoute, isPersonsRoute, type AppRoute } from '../routing';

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

function AccessDeniedPanel({ messageKey }: { messageKey: TranslationKey }) {
  const { t } = useI18n();
  return (
    <section className="status-panel">
      <p role="alert">{t(messageKey)}</p>
    </section>
  );
}

function accessDeniedKey(route: AppRoute): TranslationKey {
  return isPermissionsRoute(route)
    ? 'permissions.error.accessDenied'
    : 'persons.error.accessDenied';
}

interface AuthenticatedRouteProps {
  profile: UserProfile;
  route: AppRoute;
  personApi: PersonApi;
  permissionApi: PermissionMatrixApi;
  accessToken: string;
  onNavigate: (route: AppRoute) => void;
}

function AuthenticatedRoute({
  profile,
  route,
  personApi,
  permissionApi,
  accessToken,
  onNavigate,
}: AuthenticatedRouteProps) {
  const isAdmin = profile.profiles.includes('ADMINISTRATEUR');
  if ((isPersonsRoute(route) || isPermissionsRoute(route)) && !isAdmin) {
    return <AccessDeniedPanel messageKey={accessDeniedKey(route)} />;
  }
  switch (route.name) {
    case 'profile':
      return <ProfilePage profile={profile} />;
    case 'permissions':
      return <PermissionsMatrixPage permissionApi={permissionApi} accessToken={accessToken} />;
    case 'persons':
      return (
        <PersonsPage
          personApi={personApi}
          accessToken={accessToken}
          onOpenPerson={(personId) => {
            onNavigate({ name: 'person-detail', personId });
          }}
          onCreatePerson={() => {
            onNavigate({ name: 'person-create' });
          }}
        />
      );
    case 'person-create':
      return (
        <PersonCreatePage
          personApi={personApi}
          accessToken={accessToken}
          onCreated={(person) => {
            onNavigate({ name: 'person-detail', personId: person.id });
          }}
          onCancel={() => {
            onNavigate({ name: 'persons' });
          }}
        />
      );
    case 'person-detail':
      return (
        <PersonDetailPage
          key={route.personId}
          personApi={personApi}
          accessToken={accessToken}
          personId={route.personId}
          onBack={() => {
            onNavigate({ name: 'persons' });
          }}
        />
      );
    default:
      return <DashboardPage profile={profile} />;
  }
}

interface AuthenticatedSpaceProps {
  user: AuthenticatedUser;
  profileApi: ProfileApi;
  personApi: PersonApi;
  permissionApi: PermissionMatrixApi;
  route: AppRoute;
  onNavigate: (route: AppRoute) => void;
  onSessionCheck: () => Promise<AuthenticatedUser | null>;
  onProfileResolved?: (profile: UserProfile | null) => void;
}

export function AuthenticatedSpace({
  user,
  profileApi,
  personApi,
  permissionApi,
  route,
  onNavigate,
  onSessionCheck,
  onProfileResolved,
}: AuthenticatedSpaceProps) {
  const { t } = useI18n();
  const [state, setState] = useState<ProfileState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);
  const authRetryAttempted = useRef(false);

  useEffect(() => {
    let cancelled = false;

    async function handleUnauthorized(): Promise<void> {
      if (authRetryAttempted.current) {
        onProfileResolved?.(null);
        setState({ status: 'error', reason: 'session' });
        return;
      }
      authRetryAttempted.current = true;
      const refreshed = await onSessionCheck();
      if (cancelled || refreshed === null) {
        return;
      }
      if (refreshed.accessToken === user.accessToken) {
        onProfileResolved?.(null);
        setState({ status: 'error', reason: 'session' });
      }
    }

    async function loadProfile() {
      try {
        const profile = await profileApi.getMyProfile(user.accessToken);
        authRetryAttempted.current = false;
        if (!cancelled) {
          onProfileResolved?.(profile);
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
        onProfileResolved?.(null);
        setState({ status: 'error', reason });
      }
    }

    void loadProfile();
    return () => {
      cancelled = true;
    };
  }, [attempt, onProfileResolved, onSessionCheck, profileApi, user.accessToken]);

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

  return (
    <AuthenticatedRoute
      profile={state.profile}
      route={route}
      personApi={personApi}
      permissionApi={permissionApi}
      accessToken={user.accessToken}
      onNavigate={onNavigate}
    />
  );
}
