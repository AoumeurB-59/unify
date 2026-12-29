import { Alert, AlertDescription } from '@/components/ui/alert';
import { ErrorPanel } from '@/components/patterns/error-panel';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { useEffect, useRef, useState } from 'react';
import type { UserAccountApi } from '../api/accounts';
import type { AuditApi } from '../api/audit';
import type { DesignSystemApi } from '../api/designSystem';
import type { LoginHistoryApi } from '../api/loginHistory';
import type { PermissionMatrixApi } from '../api/permissions';
import type { PersonApi } from '../api/persons';
import { ProfileApiError, type ProfileApi, type UserProfile } from '../api/profile';
import type { AuthenticatedUser } from '../auth/authClient';
import { useI18n } from '../i18n/I18nProvider';
import {
  canReadAudit,
  canReadDesignSystem,
  canReadPermissions,
  canReadPersons,
  canReadProfiles,
  hasEffectivePermission,
} from '../permissions/effective';
import type { TranslationKey } from '../i18n/translations';
import { AuditLogPage } from '../pages/AuditLogPage';
import { DashboardPage } from '../pages/DashboardPage';
import { DesignSystemThemesPage } from '../pages/DesignSystemThemesPage';
import { PermissionsMatrixPage } from '../pages/PermissionsMatrixPage';
import { PersonCreatePage } from '../pages/PersonCreatePage';
import { PersonDetailPage } from '../pages/PersonDetailPage';
import { PersonsPage } from '../pages/PersonsPage';
import { ProfilePage } from '../pages/ProfilePage';
import { ProfilesPage } from '../pages/ProfilesPage';
import {
  isAuditRoute,
  isDesignSystemRoute,
  isPermissionsRoute,
  isProfilesRoute,
  type AppRoute,
} from '../routing';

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
    <Alert variant="danger" className="max-w-xl">
      <AlertDescription>{t(messageKey)}</AlertDescription>
    </Alert>
  );
}

function accessDeniedKey(route: AppRoute): TranslationKey {
  if (isDesignSystemRoute(route)) {
    return 'designSystem.error.accessDenied';
  }
  if (isAuditRoute(route)) {
    return 'audit.error.accessDenied';
  }
  if (isProfilesRoute(route)) {
    return 'profiles.error.accessDenied';
  }
  return isPermissionsRoute(route)
    ? 'permissions.error.accessDenied'
    : 'persons.error.accessDenied';
}

function canAccessRoute(profile: UserProfile, route: AppRoute): boolean {
  const permissions = profile.effectivePermissions;
  switch (route.name) {
    case 'persons':
    case 'person-detail':
      return canReadPersons(permissions);
    case 'person-create':
      return (
        canReadPersons(permissions) &&
        hasEffectivePermission(permissions, 'person', 'person', 'CREATE')
      );
    case 'permissions':
      return canReadPermissions(permissions);
    case 'profiles':
      return canReadProfiles(permissions);
    case 'audit':
      return canReadAudit(permissions);
    case 'design-system':
      return canReadDesignSystem(permissions);
    default:
      return true;
  }
}

interface AuthenticatedRouteProps {
  profile: UserProfile;
  route: AppRoute;
  profileApi: ProfileApi;
  personApi: PersonApi;
  accountApi: UserAccountApi;
  permissionApi: PermissionMatrixApi;
  auditApi: AuditApi;
  loginHistoryApi: LoginHistoryApi;
  designSystemApi: DesignSystemApi;
  accessToken: string;
  onNavigate: (route: AppRoute) => void;
  onProfileUpdated: (profile: UserProfile) => void;
}

function AuthenticatedRoute({
  profile,
  route,
  profileApi,
  personApi,
  accountApi,
  permissionApi,
  auditApi,
  loginHistoryApi,
  designSystemApi,
  accessToken,
  onNavigate,
  onProfileUpdated,
}: AuthenticatedRouteProps) {
  if (!canAccessRoute(profile, route)) {
    return <AccessDeniedPanel messageKey={accessDeniedKey(route)} />;
  }
  switch (route.name) {
    case 'profile':
      return (
        <ProfilePage
          profile={profile}
          profileApi={profileApi}
          loginHistoryApi={loginHistoryApi}
          accessToken={accessToken}
          onProfileUpdated={onProfileUpdated}
        />
      );
    case 'permissions':
      return (
        <PermissionsMatrixPage
          permissionApi={permissionApi}
          profileApi={profileApi}
          accessToken={accessToken}
          effectivePermissions={profile.effectivePermissions}
        />
      );
    case 'profiles':
      return (
        <ProfilesPage
          profileApi={profileApi}
          accessToken={accessToken}
          canCreate={hasEffectivePermission(
            profile.effectivePermissions,
            'identity',
            'profile',
            'CREATE',
          )}
          canUpdate={hasEffectivePermission(
            profile.effectivePermissions,
            'identity',
            'profile',
            'UPDATE',
          )}
          canDelete={hasEffectivePermission(
            profile.effectivePermissions,
            'identity',
            'profile',
            'DELETE',
          )}
        />
      );
    case 'audit':
      return <AuditLogPage auditApi={auditApi} accessToken={accessToken} />;
    case 'design-system':
      return (
        <DesignSystemThemesPage
          designSystemApi={designSystemApi}
          accessToken={accessToken}
          effectivePermissions={profile.effectivePermissions}
        />
      );
    case 'persons':
      return (
        <PersonsPage
          personApi={personApi}
          accessToken={accessToken}
          effectivePermissions={profile.effectivePermissions}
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
          accountApi={accountApi}
          accessToken={accessToken}
          personId={route.personId}
          effectivePermissions={profile.effectivePermissions}
          permissionApi={permissionApi}
          profileApi={profileApi}
          profiles={profile.profiles}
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
  accountApi: UserAccountApi;
  permissionApi: PermissionMatrixApi;
  auditApi: AuditApi;
  loginHistoryApi: LoginHistoryApi;
  designSystemApi: DesignSystemApi;
  route: AppRoute;
  onNavigate: (route: AppRoute) => void;
  onSessionCheck: () => Promise<AuthenticatedUser | null>;
  onProfileResolved?: (profile: UserProfile | null) => void;
  onProfileUpdated?: (profile: UserProfile) => void;
}

export function AuthenticatedSpace({
  user,
  profileApi,
  personApi,
  accountApi,
  permissionApi,
  auditApi,
  loginHistoryApi,
  designSystemApi,
  route,
  onNavigate,
  onSessionCheck,
  onProfileResolved,
  onProfileUpdated,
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

  function handleProfileUpdated(updated: UserProfile) {
    setState({ status: 'ready', profile: updated });
    onProfileResolved?.(updated);
    onProfileUpdated?.(updated);
  }

  if (state.status === 'loading') {
    return (
      <LoadingSkeleton
        label={t('dashboard.loading')}
        variant="card"
        rows={3}
        className="mx-auto max-w-xl"
      />
    );
  }

  if (state.status === 'error') {
    const message = t(errorMessageKey(state.reason));
    if (state.reason === 'retryable') {
      return (
        <ErrorPanel
          message={message}
          onRetry={handleRetry}
          retryLabel={t('profile.retry')}
          className="mx-auto"
        />
      );
    }
    return (
      <Alert variant="danger" className="max-w-xl">
        <AlertDescription>{message}</AlertDescription>
      </Alert>
    );
  }

  return (
    <AuthenticatedRoute
      profile={state.profile}
      route={route}
      profileApi={profileApi}
      personApi={personApi}
      accountApi={accountApi}
      permissionApi={permissionApi}
      auditApi={auditApi}
      loginHistoryApi={loginHistoryApi}
      designSystemApi={designSystemApi}
      accessToken={user.accessToken}
      onNavigate={onNavigate}
      onProfileUpdated={handleProfileUpdated}
    />
  );
}
