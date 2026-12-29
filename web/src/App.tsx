import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { Toaster } from '@/components/ui/sonner';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import ShowcasePage from '@showcase';
import { LogInIcon, ShieldCheckIcon } from 'lucide-react';
import { useCallback, useState, type ReactNode } from 'react';
import { httpUserAccountApi, type UserAccountApi } from './api/accounts';
import { httpAuditApi, type AuditApi } from './api/audit';
import { httpDesignSystemApi, type DesignSystemApi } from './api/designSystem';
import { httpLoginHistoryApi, type LoginHistoryApi } from './api/loginHistory';
import { httpPermissionMatrixApi, type PermissionMatrixApi } from './api/permissions';
import { httpPersonApi, type PersonApi } from './api/persons';
import {
  httpProfileApi,
  type ProfileApi,
  type ProfileDetails,
  type UserProfile,
} from './api/profile';
import { oidcAuthClient, type AuthClient, type AuthenticatedUser } from './auth/authClient';
import { useAuthSession } from './auth/useAuthSession';
import { AppHeader } from './components/AppHeader';
import { AppShell } from './components/AppShell';
import { AuthenticatedSpace } from './components/AuthenticatedSpace';
import { useI18n } from './i18n/I18nProvider';
import type { TranslationKey } from './i18n/translations';
import { PreferencesProvider } from './preferences/PreferencesProvider';
import {
  canReadAudit,
  canReadDesignSystem,
  canReadPermissions,
  canReadPersons,
  canReadProfiles,
} from './permissions/effective';
import { EmailChangeConfirmationPage } from './pages/EmailChangeConfirmationPage';
import { isPublicRoute, useRoute, type AppRoute } from './routing';
import { isShowcaseEnabled } from './showcase/enabled';

export interface AppProps {
  auth?: AuthClient;
  profileApi?: ProfileApi;
  personApi?: PersonApi;
  accountApi?: UserAccountApi;
  permissionApi?: PermissionMatrixApi;
  auditApi?: AuditApi;
  loginHistoryApi?: LoginHistoryApi;
  designSystemApi?: DesignSystemApi;
}

interface ProfileSnapshot {
  token: string;
  profile: UserProfile | null;
}

function resolvedProfile(
  user: AuthenticatedUser,
  access: ProfileSnapshot | null,
): UserProfile | null {
  if (access?.token !== user.accessToken) {
    return null;
  }
  return access.profile;
}

function shellProfiles(profile: UserProfile | null): {
  profiles: readonly string[];
  profileDetails: readonly ProfileDetails[];
} {
  return {
    profiles: profile?.profiles ?? [],
    profileDetails: profile?.profileDetails ?? [],
  };
}

function SkipLink() {
  const { t } = useI18n();
  return (
    <a
      className="sr-only focus:not-sr-only focus:absolute focus:start-3 focus:top-3 focus:z-50 focus:inline-flex focus:min-h-11 focus:items-center focus:rounded-md focus:bg-primary focus:px-4 focus:font-semibold focus:text-primary-foreground"
      href="#contenu"
    >
      {t('a11y.skipToContent')}
    </a>
  );
}

function ActionError({ error }: { error: TranslationKey | null }) {
  const { t } = useI18n();
  if (error === null) {
    return null;
  }
  return (
    <Alert variant="danger" className="w-full max-w-xl">
      <AlertDescription>{t(error)}</AlertDescription>
    </Alert>
  );
}

function AuthLoading() {
  const { t } = useI18n();
  return (
    <LoadingSkeleton
      label={t('auth.loading')}
      variant="card"
      rows={2}
      className="mx-auto max-w-xl"
    />
  );
}

interface LoginActionProps {
  actionError: TranslationKey | null;
  onLogin: () => void;
}

function LoginAction({ actionError, onLogin }: LoginActionProps) {
  const { t } = useI18n();
  return (
    <>
      <ActionError error={actionError} />
      <div>
        <Button type="button" onClick={onLogin}>
          <LogInIcon aria-hidden="true" />
          {t('auth.login')}
        </Button>
      </div>
    </>
  );
}

interface AnonymousScreenProps {
  sessionExpired: boolean;
  actionError: TranslationKey | null;
  onLogin: () => void;
}

function AnonymousScreen({ sessionExpired, actionError, onLogin }: AnonymousScreenProps) {
  const { t } = useI18n();
  return (
    <Card className="mx-auto w-full max-w-xl gap-4 p-6 sm:p-8">
      <div className="flex items-start gap-3">
        <span
          aria-hidden="true"
          className="grid size-11 shrink-0 place-items-center rounded-full bg-secondary text-primary"
        >
          <ShieldCheckIcon className="size-5" />
        </span>
        <p className="m-0 text-lg font-semibold text-card-foreground">{t('app.tagline')}</p>
      </div>
      {sessionExpired && (
        <Alert variant="danger">
          <AlertDescription>{t('auth.sessionExpired')}</AlertDescription>
        </Alert>
      )}
      <LoginAction actionError={actionError} onLogin={onLogin} />
    </Card>
  );
}

interface LoginErrorScreenProps {
  actionError: TranslationKey | null;
  onLogin: () => void;
}

function LoginErrorScreen({ actionError, onLogin }: LoginErrorScreenProps) {
  const { t } = useI18n();
  return (
    <Card className="mx-auto w-full max-w-xl gap-4 p-6 sm:p-8">
      <Alert variant="danger">
        <AlertDescription>{t('auth.loginError')}</AlertDescription>
      </Alert>
      <LoginAction actionError={actionError} onLogin={onLogin} />
    </Card>
  );
}

interface AppContentProps extends Required<AppProps> {
  route: AppRoute;
  navigate: (route: AppRoute) => void;
}

function shellDisplayName(
  user: AuthenticatedUser,
  editedName: { token: string; name: string } | null,
): string {
  return editedName?.token === user.accessToken ? editedName.name : user.name;
}

function AppContent({
  auth,
  profileApi,
  personApi,
  accountApi,
  permissionApi,
  auditApi,
  loginHistoryApi,
  designSystemApi,
  route,
  navigate,
}: AppContentProps) {
  const { language } = useI18n();
  const { state, actionError, login, logout, checkSession } = useAuthSession(auth);
  const [profileSnapshot, setProfileSnapshot] = useState<ProfileSnapshot | null>(null);
  const [editedShellName, setEditedShellName] = useState<{
    token: string;
    name: string;
  } | null>(null);
  const authenticatedUser = state.status === 'authenticated' ? state.user : null;

  const handleProfileResolved = useCallback(
    (profile: UserProfile | null) => {
      if (authenticatedUser === null) {
        return;
      }
      setProfileSnapshot({ token: authenticatedUser.accessToken, profile });
    },
    [authenticatedUser],
  );

  function handleLogin() {
    void login(language);
  }

  const handleLogout = useCallback(() => {
    void logout();
  }, [logout]);

  if (state.status !== 'authenticated') {
    let content: ReactNode;
    if (state.status === 'loading') {
      content = <AuthLoading />;
    } else if (state.status === 'anonymous') {
      content = (
        <AnonymousScreen
          sessionExpired={state.sessionExpired}
          actionError={actionError}
          onLogin={handleLogin}
        />
      );
    } else {
      content = <LoginErrorScreen actionError={actionError} onLogin={handleLogin} />;
    }

    return (
      <>
        <SkipLink />
        <AppHeader />
        <main
          id="contenu"
          className="mx-auto w-full max-w-5xl px-4 py-8 outline-none md:px-6"
          tabIndex={-1}
        >
          {content}
        </main>
      </>
    );
  }

  const profile = resolvedProfile(state.user, profileSnapshot);
  const effectivePermissions = profile?.effectivePermissions ?? [];
  const shellUserName = shellDisplayName(state.user, editedShellName);
  const shellProfile = shellProfiles(profile);

  return (
    <>
      <SkipLink />
      <AppShell
        userName={shellUserName}
        profiles={shellProfile.profiles}
        profileDetails={shellProfile.profileDetails}
        route={route}
        onNavigate={navigate}
        onLogout={handleLogout}
        canManagePersons={canReadPersons(effectivePermissions)}
        canManagePermissions={canReadPermissions(effectivePermissions)}
        canViewProfiles={canReadProfiles(effectivePermissions)}
        canViewAudit={canReadAudit(effectivePermissions)}
        canManageDesignSystem={canReadDesignSystem(effectivePermissions)}
      >
        <ActionError error={actionError} />
        <AuthenticatedSpace
          user={state.user}
          profileApi={profileApi}
          personApi={personApi}
          accountApi={accountApi}
          permissionApi={permissionApi}
          auditApi={auditApi}
          loginHistoryApi={loginHistoryApi}
          designSystemApi={designSystemApi}
          route={route}
          onNavigate={navigate}
          onSessionCheck={checkSession}
          onProfileResolved={handleProfileResolved}
          onProfileUpdated={(updated) => {
            setEditedShellName({
              token: state.user.accessToken,
              name: `${updated.firstName} ${updated.lastName}`.trim(),
            });
          }}
        />
      </AppShell>
    </>
  );
}

function RoutedApplication(props: Required<AppProps>) {
  const { language } = useI18n();
  const { route, navigate } = useRoute();

  if (isPublicRoute(route)) {
    return (
      <EmailChangeConfirmationPage
        profileApi={props.profileApi}
        onLogin={() => {
          void props.auth.login(language).catch(() => undefined);
        }}
      />
    );
  }

  if (route.name === 'showcase' && isShowcaseEnabled()) {
    return (
      <main id="contenu" className="mx-auto w-full max-w-6xl px-4 py-8 md:px-6">
        <ShowcasePage />
      </main>
    );
  }

  return <AppContent {...props} route={route} navigate={navigate} />;
}

export function App({
  auth = oidcAuthClient,
  profileApi = httpProfileApi,
  personApi = httpPersonApi,
  accountApi = httpUserAccountApi,
  permissionApi = httpPermissionMatrixApi,
  auditApi = httpAuditApi,
  loginHistoryApi = httpLoginHistoryApi,
  designSystemApi = httpDesignSystemApi,
}: AppProps) {
  return (
    <PreferencesProvider>
      <RoutedApplication
        auth={auth}
        profileApi={profileApi}
        personApi={personApi}
        accountApi={accountApi}
        permissionApi={permissionApi}
        auditApi={auditApi}
        loginHistoryApi={loginHistoryApi}
        designSystemApi={designSystemApi}
      />
      <Toaster />
    </PreferencesProvider>
  );
}
