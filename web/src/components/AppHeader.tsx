import type { MouseEvent, ReactNode } from 'react';
import { useI18n } from '../i18n/I18nProvider';
import {
  isAuditRoute,
  isPermissionsRoute,
  isPersonsRoute,
  pathForRoute,
  type AppRoute,
} from '../routing';
import { LanguageSwitcher } from './LanguageSwitcher';
import { ThemeToggle } from './ThemeToggle';

const DASHBOARD_ROUTE: AppRoute = { name: 'dashboard' };
const PROFILE_ROUTE: AppRoute = { name: 'profile' };
const PERSONS_ROUTE: AppRoute = { name: 'persons' };
const PERMISSIONS_ROUTE: AppRoute = { name: 'permissions' };
const AUDIT_ROUTE: AppRoute = { name: 'audit' };

function isPlainLeftClick(event: MouseEvent<HTMLAnchorElement>): boolean {
  return (
    event.button === 0 &&
    !event.metaKey &&
    !event.ctrlKey &&
    !event.shiftKey &&
    !event.altKey &&
    !event.defaultPrevented
  );
}

interface NavLinkProps {
  route: AppRoute;
  current: boolean;
  onNavigate: (route: AppRoute) => void;
  children: ReactNode;
}

function NavLink({ route, current, onNavigate, children }: NavLinkProps) {
  const href = pathForRoute(route);

  function handleClick(event: MouseEvent<HTMLAnchorElement>) {
    if (!isPlainLeftClick(event)) {
      return;
    }
    event.preventDefault();
    onNavigate(route);
  }

  return (
    <a href={href} aria-current={current ? 'page' : undefined} onClick={handleClick}>
      {children}
    </a>
  );
}

interface AppHeaderProps {
  authenticated: boolean;
  route: AppRoute;
  onNavigate: (route: AppRoute) => void;
  onLogout: () => void;
  userName?: string;
  canManagePersons: boolean;
  canManagePermissions: boolean;
  canViewAudit: boolean;
}

export function AppHeader({
  authenticated,
  route,
  onNavigate,
  onLogout,
  userName,
  canManagePersons,
  canManagePermissions,
  canViewAudit,
}: AppHeaderProps) {
  const { t } = useI18n();

  return (
    <header className="app-header">
      <h1 className="brand">Unify</h1>

      {authenticated && (
        <nav className="app-nav" aria-label={t('nav.main')}>
          <ul>
            <li>
              <NavLink
                route={DASHBOARD_ROUTE}
                current={route.name === 'dashboard'}
                onNavigate={onNavigate}
              >
                {t('nav.dashboard')}
              </NavLink>
            </li>
            <li>
              <NavLink
                route={PROFILE_ROUTE}
                current={route.name === 'profile'}
                onNavigate={onNavigate}
              >
                {t('nav.profile')}
              </NavLink>
            </li>
            {canManagePersons && (
              <li>
                <NavLink
                  route={PERSONS_ROUTE}
                  current={isPersonsRoute(route)}
                  onNavigate={onNavigate}
                >
                  {t('nav.persons')}
                </NavLink>
              </li>
            )}
            {canManagePermissions && (
              <li>
                <NavLink
                  route={PERMISSIONS_ROUTE}
                  current={isPermissionsRoute(route)}
                  onNavigate={onNavigate}
                >
                  {t('nav.permissions')}
                </NavLink>
              </li>
            )}
            {canViewAudit && (
              <li>
                <NavLink route={AUDIT_ROUTE} current={isAuditRoute(route)} onNavigate={onNavigate}>
                  {t('nav.audit')}
                </NavLink>
              </li>
            )}
          </ul>
        </nav>
      )}

      <div className="header-controls">
        {authenticated && userName !== undefined && <span className="user-name">{userName}</span>}
        <LanguageSwitcher />
        <ThemeToggle />
        {authenticated && (
          <button type="button" className="button button-secondary" onClick={onLogout}>
            {t('auth.logout')}
          </button>
        )}
      </div>
    </header>
  );
}
