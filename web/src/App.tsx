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
import { useRoute } from './routing';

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
    <p role="alert" className="alert">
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
    <section className="login-panel">
      <p className="lead">{t('app.tagline')}</p>
      {sessionExpired && (
        <p role="alert" className="alert">
          {t('auth.sessionExpired')}
        </p>
      )}
      <ActionError error={actionError} />
      <button type="button" className="button" onClick={onLogin}>
        {t('auth.login')}
      </button>
    </section>
  );
}

function AppContent({
  auth,
  profileApi,
  personApi,
  accountApi,
  permissionApi,
  auditApi,
  loginHistoryApi,
}: Required<AppProps>) {
  const { t, language } = useI18n();
  const { route, navigate } = useRoute();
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
      <p role="status" className="muted">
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
      <section className="status-panel">
        <p role="alert">{t('auth.loginError')}</p>
        <ActionError error={actionError} />
        <button type="button" className="button" onClick={handleLogin}>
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
      <a className="skip-link" href="#contenu">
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
      <main id="contenu" className="app-main" tabIndex={-1}>
        {content}
      </main>
    </>
  );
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
      <AppContent
        auth={auth}
        profileApi={profileApi}
        personApi={personApi}
        accountApi={accountApi}
        permissionApi={permissionApi}
        auditApi={auditApi}
        loginHistoryApi={loginHistoryApi}
      />
    </PreferencesProvider>
  );
}
