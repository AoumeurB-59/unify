import { useCallback, useEffect, useState } from 'react';
import { isShowcaseEnabled } from './showcase/enabled';

export type AppRoute =
  | { name: 'dashboard' }
  | { name: 'profile' }
  | { name: 'persons' }
  | { name: 'person-create' }
  | { name: 'person-detail'; personId: string }
  | { name: 'permissions' }
  | { name: 'audit' }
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
  '/audit': { name: 'audit' },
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

export function isAuditRoute(route: AppRoute): boolean {
  return route.name === 'audit';
}

export function isEmailChangeConfirmationRoute(route: AppRoute): boolean {
  return route.name === 'email-change-confirm';
}

/** Indique si la route est accessible sans session ni garde d'authentification. */
export function isPublicRoute(route: AppRoute): boolean {
  return isEmailChangeConfirmationRoute(route);
}

export function pathForRoute(route: AppRoute): string {
  switch (route.name) {
    case 'dashboard':
      return '/';
    case 'profile':
      return '/profil';
    case 'persons':
      return '/personnes';
    case 'person-create':
      return '/personnes/nouvelle';
    case 'person-detail':
      return `/personnes/${encodeURIComponent(route.personId)}`;
    case 'permissions':
      return '/permissions';
    case 'audit':
      return '/audit';
    case 'showcase':
      return '/design-system';
    case 'email-change-confirm':
      return '/confirmer-email';
  }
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
