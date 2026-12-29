import { Avatar, AvatarFallback } from '@/components/ui/avatar';
import { Button } from '@/components/ui/button';
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from '@/components/ui/sheet';
import { cn } from '@/lib/utils';
import {
  LayoutDashboardIcon,
  LogOutIcon,
  MenuIcon,
  IdCardIcon,
  PaletteIcon,
  PanelLeftCloseIcon,
  PanelLeftOpenIcon,
  ScrollTextIcon,
  ShieldCheckIcon,
  UserRoundIcon,
  UsersIcon,
  type LucideIcon,
} from 'lucide-react';
import { useState, useId, type MouseEvent, type ReactNode } from 'react';
import type { ProfileCode, ProfileDetails } from '../api/profile';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';
import {
  isAuditRoute,
  isDesignSystemRoute,
  isPermissionsRoute,
  isPersonsRoute,
  pathForRoute,
  type AppRoute,
} from '../routing';
import { BrandGlyph } from './BrandGlyph';
import { LanguageSwitcher } from './LanguageSwitcher';
import { ProfileBadges } from './ProfileBadges';
import { ThemeSelector } from './ThemeSelector';
import { ThemeToggle } from './ThemeToggle';

const DASHBOARD_ROUTE: AppRoute = { name: 'dashboard' };
const PROFILE_ROUTE: AppRoute = { name: 'profile' };
const PERSONS_ROUTE: AppRoute = { name: 'persons' };
const PERMISSIONS_ROUTE: AppRoute = { name: 'permissions' };
const PROFILES_ROUTE: AppRoute = { name: 'profiles' };
const AUDIT_ROUTE: AppRoute = { name: 'audit' };
const DESIGN_SYSTEM_ROUTE: AppRoute = { name: 'design-system' };

const PAGE_TITLE_KEYS: Partial<Record<AppRoute['name'], TranslationKey>> = {
  dashboard: 'dashboard.title',
  profile: 'profile.title',
  persons: 'persons.title',
  'person-create': 'persons.createTitle',
  'person-detail': 'persons.detailTitle',
  permissions: 'permissions.title',
  profiles: 'profiles.title',
  audit: 'audit.title',
  'design-system': 'designSystem.title',
};

function pageTitleKey(route: AppRoute): TranslationKey {
  return PAGE_TITLE_KEYS[route.name] ?? 'dashboard.title';
}

function initialsFromName(name: string): string {
  const parts = name
    .trim()
    .split(/\s+/)
    .filter((part) => part.length > 0);
  if (parts.length === 0) {
    return '?';
  }
  const first = parts[0]?.charAt(0) ?? '';
  const last = parts.length > 1 ? (parts[parts.length - 1]?.charAt(0) ?? '') : '';
  return `${first}${last}`.toUpperCase();
}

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

interface RoutePermissions {
  canManagePersons: boolean;
  canManagePermissions: boolean;
  canViewProfiles?: boolean;
  canViewAudit: boolean;
  canManageDesignSystem: boolean;
}

interface NavItemProps {
  route: AppRoute;
  current: boolean;
  collapsed: boolean;
  icon: LucideIcon;
  label: string;
  onNavigate: (route: AppRoute) => void;
}

function NavItem({ route, current, collapsed, icon: Icon, label, onNavigate }: NavItemProps) {
  const href = pathForRoute(route);

  function handleClick(event: MouseEvent<HTMLAnchorElement>) {
    if (!isPlainLeftClick(event)) {
      return;
    }
    event.preventDefault();
    onNavigate(route);
  }

  return (
    <li>
      <a
        href={href}
        aria-current={current ? 'page' : undefined}
        className={cn(
          'flex min-h-11 items-center gap-3 rounded-md px-3 py-2 text-sm font-medium text-foreground no-underline transition-colors duration-150 hover:bg-secondary hover:text-secondary-foreground aria-[current=page]:bg-secondary aria-[current=page]:font-semibold aria-[current=page]:text-primary motion-reduce:transition-none',
          collapsed && 'justify-center px-2',
        )}
        onClick={handleClick}
      >
        <Icon aria-hidden="true" className="size-5 shrink-0" />
        <span className={cn('truncate', collapsed && 'sr-only')}>{label}</span>
      </a>
    </li>
  );
}

interface NavGroupProps {
  id: string;
  label: string;
  collapsed: boolean;
  children: ReactNode;
}

function NavGroup({ id, label, collapsed, children }: NavGroupProps) {
  return (
    <div className="space-y-1">
      <p
        id={id}
        className={cn(
          'm-0 px-3 pt-2 pb-1 text-xs font-semibold tracking-wide text-muted-foreground uppercase',
          collapsed && 'sr-only',
        )}
      >
        {label}
      </p>
      <ul aria-labelledby={id} className="m-0 list-none space-y-1 p-0">
        {children}
      </ul>
    </div>
  );
}

interface SidebarNavigationProps extends RoutePermissions {
  route: AppRoute;
  collapsed: boolean;
  onNavigate: (route: AppRoute) => void;
}

function SidebarNavigation({
  route,
  collapsed,
  onNavigate,
  canManagePersons,
  canManagePermissions,
  canViewProfiles,
  canViewAudit,
  canManageDesignSystem,
}: SidebarNavigationProps) {
  const { t } = useI18n();
  const idPrefix = useId();
  const hasAdminLinks = [
    canManagePersons,
    canManagePermissions,
    canViewProfiles,
    canViewAudit,
    canManageDesignSystem,
  ].some(Boolean);

  return (
    <nav aria-label={t('nav.main')} data-slot="app-navigation" className="space-y-4">
      <NavGroup id={`${idPrefix}-space`} label={t('nav.group.space')} collapsed={collapsed}>
        <NavItem
          route={DASHBOARD_ROUTE}
          current={route.name === 'dashboard'}
          collapsed={collapsed}
          icon={LayoutDashboardIcon}
          label={t('nav.dashboard')}
          onNavigate={onNavigate}
        />
        <NavItem
          route={PROFILE_ROUTE}
          current={route.name === 'profile'}
          collapsed={collapsed}
          icon={UserRoundIcon}
          label={t('nav.profile')}
          onNavigate={onNavigate}
        />
      </NavGroup>
      {hasAdminLinks && (
        <NavGroup
          id={`${idPrefix}-administration`}
          label={t('nav.group.administration')}
          collapsed={collapsed}
        >
          {canManagePersons && (
            <NavItem
              route={PERSONS_ROUTE}
              current={isPersonsRoute(route)}
              collapsed={collapsed}
              icon={UsersIcon}
              label={t('nav.persons')}
              onNavigate={onNavigate}
            />
          )}
          {canManagePermissions && (
            <NavItem
              route={PERMISSIONS_ROUTE}
              current={isPermissionsRoute(route)}
              collapsed={collapsed}
              icon={ShieldCheckIcon}
              label={t('nav.permissions')}
              onNavigate={onNavigate}
            />
          )}
          {canViewProfiles && (
            <NavItem
              route={PROFILES_ROUTE}
              current={route.name === 'profiles'}
              collapsed={collapsed}
              icon={IdCardIcon}
              label={t('nav.profiles')}
              onNavigate={onNavigate}
            />
          )}
          {canViewAudit && (
            <NavItem
              route={AUDIT_ROUTE}
              current={isAuditRoute(route)}
              collapsed={collapsed}
              icon={ScrollTextIcon}
              label={t('nav.audit')}
              onNavigate={onNavigate}
            />
          )}
          {canManageDesignSystem && (
            <NavItem
              route={DESIGN_SYSTEM_ROUTE}
              current={isDesignSystemRoute(route)}
              collapsed={collapsed}
              icon={PaletteIcon}
              label={t('nav.designSystem')}
              onNavigate={onNavigate}
            />
          )}
        </NavGroup>
      )}
    </nav>
  );
}

interface UserCardProps {
  userName: string;
  profiles: readonly ProfileCode[];
  profileDetails: readonly ProfileDetails[];
  collapsed: boolean;
}

function UserCard({ userName, profiles, profileDetails, collapsed }: UserCardProps) {
  const { t } = useI18n();

  return (
    <div
      data-slot="user-card"
      className={cn('flex items-center gap-3', collapsed && 'justify-center')}
    >
      <Avatar aria-hidden="true" className="size-10 shrink-0 border border-border bg-primary/10">
        <AvatarFallback className="bg-transparent text-sm font-semibold text-primary">
          {initialsFromName(userName)}
        </AvatarFallback>
      </Avatar>
      <div className={cn('min-w-0 flex-1 space-y-1', collapsed && 'sr-only')}>
        <p className="m-0 truncate text-sm font-semibold text-foreground">{userName}</p>
        {profiles.length > 0 && (
          <ProfileBadges
            profiles={profiles}
            profileDetails={profileDetails}
            label={t('accounts.profilesLabel')}
          />
        )}
      </div>
    </div>
  );
}

function BrandMark({ collapsed }: { collapsed: boolean }) {
  return (
    <div className="flex min-h-16 items-center gap-2 border-b border-border px-4">
      <BrandGlyph />
      <span
        aria-hidden="true"
        className={cn('truncate text-xl leading-tight text-primary', collapsed && 'sr-only')}
      >
        Unify
      </span>
    </div>
  );
}

export interface AppShellProps extends RoutePermissions {
  children: ReactNode;
  userName: string;
  profiles: readonly ProfileCode[];
  profileDetails?: readonly ProfileDetails[];
  route: AppRoute;
  onNavigate: (route: AppRoute) => void;
  onLogout: () => void;
}

export function AppShell({
  children,
  userName,
  profiles,
  profileDetails = [],
  route,
  onNavigate,
  onLogout,
  canManagePersons,
  canManagePermissions,
  canViewProfiles,
  canViewAudit,
  canManageDesignSystem,
}: AppShellProps) {
  const { t } = useI18n();
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const permissions: RoutePermissions = {
    canManagePersons,
    canManagePermissions,
    canViewProfiles,
    canViewAudit,
    canManageDesignSystem,
  };

  function handleMobileNavigate(nextRoute: AppRoute) {
    setMobileOpen(false);
    onNavigate(nextRoute);
  }

  return (
    <Sheet open={mobileOpen} onOpenChange={setMobileOpen}>
      <div data-slot="app-shell" className="flex min-h-screen w-full bg-background">
        <aside
          id="app-sidebar"
          data-slot="app-sidebar"
          data-collapsed={collapsed ? 'true' : 'false'}
          className={cn(
            'hidden shrink-0 flex-col border-e border-border bg-card md:sticky md:top-0 md:flex md:h-screen',
            collapsed ? 'md:w-16' : 'md:w-64',
          )}
        >
          <BrandMark collapsed={collapsed} />
          <div className={cn('space-y-3 border-b border-border p-3', collapsed && 'px-2')}>
            <Button
              type="button"
              variant="ghost"
              className={cn('w-full', collapsed ? 'justify-center px-2' : 'justify-start')}
              aria-label={collapsed ? t('nav.expand') : t('nav.collapse')}
              aria-expanded={!collapsed}
              aria-controls="app-sidebar"
              onClick={() => {
                setCollapsed((value) => !value);
              }}
            >
              {collapsed ? (
                <PanelLeftOpenIcon aria-hidden="true" className="rtl:-scale-x-100" />
              ) : (
                <PanelLeftCloseIcon aria-hidden="true" className="rtl:-scale-x-100" />
              )}
              <span className={cn(collapsed && 'sr-only')}>
                {collapsed ? t('nav.expand') : t('nav.collapse')}
              </span>
            </Button>
            <UserCard
              userName={userName}
              profiles={profiles}
              profileDetails={profileDetails}
              collapsed={collapsed}
            />
          </div>
          <div className="flex-1 overflow-y-auto px-2 py-3">
            <SidebarNavigation
              route={route}
              collapsed={collapsed}
              onNavigate={onNavigate}
              {...permissions}
            />
          </div>
        </aside>

        <SheetContent
          side="start"
          closeLabel={t('nav.closeMenu')}
          className="w-72 max-w-[85vw] gap-0 p-0"
        >
          <SheetHeader className="border-b border-border p-4 text-start">
            <SheetTitle asChild>
              <h1 className="m-0 flex items-center gap-2 text-xl leading-tight text-primary">
                <BrandGlyph />
                Unify
              </h1>
            </SheetTitle>
            <SheetDescription className="sr-only">{t('nav.main')}</SheetDescription>
          </SheetHeader>
          <div className="border-b border-border p-3">
            <UserCard
              userName={userName}
              profiles={profiles}
              profileDetails={profileDetails}
              collapsed={false}
            />
          </div>
          <div className="flex-1 overflow-y-auto px-2 py-3">
            <SidebarNavigation
              route={route}
              collapsed={false}
              onNavigate={handleMobileNavigate}
              {...permissions}
            />
          </div>
        </SheetContent>

        <div className="flex min-w-0 flex-1 flex-col">
          <header
            data-slot="app-topbar"
            className="sticky top-0 z-30 flex flex-wrap items-center gap-2 border-b border-border bg-card/95 px-4 py-2 backdrop-blur-sm md:px-6"
          >
            <SheetTrigger asChild>
              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="md:hidden"
                aria-label={t('nav.openMenu')}
              >
                <MenuIcon aria-hidden="true" />
              </Button>
            </SheetTrigger>
            <h1 data-slot="app-brand" className="m-0 text-lg leading-tight text-primary md:sr-only">
              Unify
            </h1>
            <p
              data-slot="topbar-title"
              className="m-0 min-w-0 flex-1 truncate text-sm font-semibold text-foreground"
            >
              {t(pageTitleKey(route))}
            </p>
            <div className="flex flex-wrap items-center gap-2">
              <LanguageSwitcher />
              <ThemeSelector />
              <ThemeToggle />
              <Button type="button" variant="secondary" onClick={onLogout}>
                <LogOutIcon aria-hidden="true" className="rtl:-scale-x-100" />
                {t('auth.logout')}
              </Button>
            </div>
          </header>
          <main
            id="contenu"
            tabIndex={-1}
            className="mx-auto w-full max-w-5xl flex-1 px-4 py-6 outline-none md:px-8 md:py-8"
          >
            {children}
          </main>
        </div>
      </div>
    </Sheet>
  );
}
