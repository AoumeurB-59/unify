import { buttonVariants } from '@/components/ui/button';
import { Toaster } from '@/components/ui/sonner';
import ShowcasePage from '@showcase';
import { useCallback, useState, type ReactNode } from 'react';
import { httpUserAccountApi, type UserAccountApi } from './api/accounts';
import { httpAuditApi, type AuditApi } from './api/audit';
import { httpLoginHistoryApi, type LoginHistoryApi } from './api/loginHistory';
import { httpPermissionMatrixApi, type PermissionMatrixApi } from './api/permissions';
import { httpPersonApi, type PersonApi } from './api/persons';
import { httpProfileApi, type ProfileApi, type UserProfile } from './api/profile';
import { oidcAuthClient, type AuthClient, type AuthenticatedUser } from './auth/authClient';
import { useAuthSession } from './auth/useAuthSession';
import { AppHeader } from './components/AppHeader';
import { AuthenticatedSpace } from './components/AuthenticatedSpace';
import { useI18n } from './i18n/I18nProvider';
import type { TranslationKey } from './i18n/translations';
import { PreferencesProvider } from './preferences/PreferencesProvider';
import { useRoute, type AppRoute } from './routing';
import { isShowcaseEnabled } from './showcase/enabled';

export interface AppProps {
  auth?: AuthClient;
  profileApi?: ProfileApi;
  personApi?: PersonApi;
  accountApi?: UserAccountApi;
  permissionApi?: PermissionMatrixApi;
  auditApi?: AuditApi;
  loginHistoryApi?: LoginHistoryApi;
}

interface AdminAccess {
  token: string;
  allowed: boolean;
}

function hasAdminAccess(user: AuthenticatedUser | null, access: AdminAccess | null): boolean {
  if (user === null || access === null) {
    return false;
  }
  return access.token === user.accessToken && access.allowed;
}

function ActionError({ error }: { error: TranslationKey | null }) {
  const { t } = useI18n();
  if (error === null) {
    return null;
  }
  return (
    <p
      role="alert"
      className="rounded-md border-s-4 border-destructive bg-[var(--color-danger-surface)] px-4 py-3 text-sm text-destructive"
    >
      {t(error)}
    </p>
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
    <section className="flex max-w-xl flex-col items-start gap-3 rounded-xl border border-border bg-card p-6 text-card-foreground">
      <p className="text-lg font-semibold">{t('app.tagline')}</p>
      {sessionExpired && (
        <p
          role="alert"
          className="rounded-md border-s-4 border-destructive bg-[var(--color-danger-surface)] px-4 py-3 text-sm text-destructive"
        >
          {t('auth.sessionExpired')}
        </p>
      )}
      <ActionError error={actionError} />
      <button type="button" className={buttonVariants()} onClick={onLogin}>
        {t('auth.login')}
      </button>
    </section>
  );
}

interface AppContentProps extends Required<AppProps> {
  route: AppRoute;
  navigate: (route: AppRoute) => void;
}

function AppContent({
  auth,
  profileApi,
  personApi,
  accountApi,
  permissionApi,
  auditApi,
  loginHistoryApi,
  route,
  navigate,
}: AppContentProps) {
  const { t, language } = useI18n();
  const { state, actionError, login, logout, checkSession } = useAuthSession(auth);
  const [adminAccess, setAdminAccess] = useState<AdminAccess | null>(null);
  const authenticatedUser = state.status === 'authenticated' ? state.user : null;

  const handleProfileResolved = useCallback(
    (profile: UserProfile | null) => {
      if (authenticatedUser === null) {
        return;
      }
      setAdminAccess({
        token: authenticatedUser.accessToken,
        allowed: profile?.profiles.includes('ADMINISTRATEUR') ?? false,
      });
    },
    [authenticatedUser],
  );

  function handleLogin() {
    void login(language);
  }

  const handleLogout = useCallback(() => {
    void logout();
  }, [logout]);

  let content: ReactNode;
  if (state.status === 'loading') {
    content = (
      <p role="status" className="text-sm text-muted-foreground">
        {t('auth.loading')}
      </p>
    );
  } else if (state.status === 'anonymous') {
    content = (
      <AnonymousScreen
        sessionExpired={state.sessionExpired}
        actionError={actionError}
        onLogin={handleLogin}
      />
    );
  } else if (state.status === 'error') {
    content = (
      <section className="flex max-w-xl flex-col items-start gap-3 rounded-xl border border-border bg-card p-6 text-card-foreground">
        <p role="alert">{t('auth.loginError')}</p>
        <ActionError error={actionError} />
        <button type="button" className={buttonVariants()} onClick={handleLogin}>
          {t('auth.login')}
        </button>
      </section>
    );
  } else {
    content = (
      <>
        <ActionError error={actionError} />
        <AuthenticatedSpace
          user={state.user}
          profileApi={profileApi}
          personApi={personApi}
          accountApi={accountApi}
          permissionApi={permissionApi}
          auditApi={auditApi}
          loginHistoryApi={loginHistoryApi}
          route={route}
          onNavigate={navigate}
          onSessionCheck={checkSession}
          onProfileResolved={handleProfileResolved}
        />
      </>
    );
  }

  const authenticated = state.status === 'authenticated';

  return (
    <>
      <a
        className="sr-only focus:not-sr-only focus:absolute focus:start-3 focus:top-3 focus:z-50 focus:rounded-md focus:bg-primary focus:px-4 focus:py-2 focus:font-semibold focus:text-primary-foreground"
        href="#contenu"
      >
        {t('a11y.skipToContent')}
      </a>
      <AppHeader
        authenticated={authenticated}
        route={route}
        onNavigate={navigate}
        onLogout={handleLogout}
        userName={authenticated ? state.user.name : undefined}
        canManagePersons={hasAdminAccess(authenticatedUser, adminAccess)}
        canManagePermissions={hasAdminAccess(authenticatedUser, adminAccess)}
        canViewAudit={hasAdminAccess(authenticatedUser, adminAccess)}
      />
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

function RoutedApplication(props: Required<AppProps>) {
  const { route, navigate } = useRoute();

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
      />
      <Toaster />
    </PreferencesProvider>
  );
}
