import { useCallback, type ReactNode } from 'react';
import { httpProfileApi, type ProfileApi } from './api/profile';
import { oidcAuthClient, type AuthClient } from './auth/authClient';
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
      {actionError !== null && (
        <p role="alert" className="alert">
          {t(actionError)}
        </p>
      )}
      <button type="button" className="button" onClick={onLogin}>
        {t('auth.login')}
      </button>
    </section>
  );
}

function AppContent({ auth, profileApi }: Required<AppProps>) {
  const { t } = useI18n();
  const { route, navigate } = useRoute();
  const { state, actionError, login, logout, checkSession } = useAuthSession(auth);

  function handleLogin() {
    void login();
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
      <section className="status-panel" role="alert">
        <p>{t('auth.loginError')}</p>
        <button type="button" className="button" onClick={handleLogin}>
          {t('auth.login')}
        </button>
      </section>
    );
  } else {
    content = (
      <>
        {actionError !== null && (
          <p role="alert" className="alert">
            {t(actionError)}
          </p>
        )}
        <AuthenticatedSpace
          user={state.user}
          profileApi={profileApi}
          route={route}
          onSessionCheck={checkSession}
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
      />
      <main id="contenu" className="app-main" tabIndex={-1}>
        {content}
      </main>
    </>
  );
}

export function App({ auth = oidcAuthClient, profileApi = httpProfileApi }: AppProps) {
  return (
    <PreferencesProvider>
      <AppContent auth={auth} profileApi={profileApi} />
    </PreferencesProvider>
  );
}
