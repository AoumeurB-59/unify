import { useCallback, useEffect, useState } from 'react';

export type AppRoute = 'dashboard' | 'profile';

const ROUTE_PATHS: Record<AppRoute, string> = {
  dashboard: '/',
  profile: '/profil',
};

export function routeFromPath(pathname: string): AppRoute {
  return pathname === ROUTE_PATHS.profile || pathname === `${ROUTE_PATHS.profile}/`
    ? 'profile'
    : 'dashboard';
}

export function pathForRoute(route: AppRoute): string {
  return ROUTE_PATHS[route];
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
