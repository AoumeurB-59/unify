import { useCallback, useEffect, useState } from 'react';
import { isShowcaseEnabled } from './showcase/enabled';

export type AppRoute =
  | { name: 'dashboard' }
  | { name: 'profile' }
  | { name: 'persons' }
  | { name: 'person-create' }
  | { name: 'person-detail'; personId: string }
  | { name: 'permissions' }
  | { name: 'profiles' }
  | { name: 'audit' }
  | { name: 'design-system' }
  | { name: 'showcase' }
  | { name: 'email-change-confirm' };

function normalizePath(pathname: string): string {
  return pathname.length > 1 && pathname.endsWith('/') ? pathname.slice(0, -1) : pathname;
}

function decodeSegment(segment: string): string {
  try {
    return decodeURIComponent(segment);
  } catch {
    return segment;
  }
}

const FIXED_ROUTES: Record<string, AppRoute> = {
  '/profil': { name: 'profile' },
  '/personnes': { name: 'persons' },
  '/personnes/nouvelle': { name: 'person-create' },
  '/permissions': { name: 'permissions' },
  '/profils': { name: 'profiles' },
  '/audit': { name: 'audit' },
  '/administration/design-system': { name: 'design-system' },
  '/confirmer-email': { name: 'email-change-confirm' },
};

export function routeFromPath(pathname: string): AppRoute {
  const normalized = normalizePath(pathname);
  const fixed = FIXED_ROUTES[normalized];
  if (fixed !== undefined) {
    return fixed;
  }
  if (normalized === '/design-system' && isShowcaseEnabled()) {
    return { name: 'showcase' };
  }
  const match = /^\/personnes\/([^/]+)$/.exec(normalized);
  const personId = match?.[1];
  if (personId !== undefined) {
    return { name: 'person-detail', personId: decodeSegment(personId) };
  }
  return { name: 'dashboard' };
}

export function isPersonsRoute(route: AppRoute): boolean {
  return (
    route.name === 'persons' || route.name === 'person-create' || route.name === 'person-detail'
  );
}

export function isPermissionsRoute(route: AppRoute): boolean {
  return route.name === 'permissions';
}

export function isProfilesRoute(route: AppRoute): boolean {
  return route.name === 'profiles';
}

export function isAuditRoute(route: AppRoute): boolean {
  return route.name === 'audit';
}

export function isDesignSystemRoute(route: AppRoute): boolean {
  return route.name === 'design-system';
}

export function isEmailChangeConfirmationRoute(route: AppRoute): boolean {
  return route.name === 'email-change-confirm';
}

/** Indique si la route est accessible sans session ni garde d'authentification. */
export function isPublicRoute(route: AppRoute): boolean {
  return isEmailChangeConfirmationRoute(route);
}

const FIXED_PATHS: Record<Exclude<AppRoute['name'], 'person-detail'>, string> = {
  dashboard: '/',
  profile: '/profil',
  persons: '/personnes',
  'person-create': '/personnes/nouvelle',
  permissions: '/permissions',
  profiles: '/profils',
  audit: '/audit',
  'design-system': '/administration/design-system',
  showcase: '/design-system',
  'email-change-confirm': '/confirmer-email',
};

export function pathForRoute(route: AppRoute): string {
  if (route.name === 'person-detail') {
    return `/personnes/${encodeURIComponent(route.personId)}`;
  }
  return FIXED_PATHS[route.name];
}

export function useRoute(): { route: AppRoute; navigate: (route: AppRoute) => void } {
  const [pathname, setPathname] = useState(() => window.location.pathname);

  useEffect(() => {
    const handlePopState = () => {
      setPathname(window.location.pathname);
    };
    window.addEventListener('popstate', handlePopState);
    return () => {
      window.removeEventListener('popstate', handlePopState);
    };
  }, []);

  const navigate = useCallback((route: AppRoute) => {
    const path = pathForRoute(route);
    window.history.pushState({}, '', path);
    setPathname(path);
  }, []);

  return { route: routeFromPath(pathname), navigate };
}
