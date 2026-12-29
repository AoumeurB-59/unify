import userEvent from '@testing-library/user-event';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ProfileCode } from '../api/profile';
import { profileDetailsFor } from '../test/fixtures';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import type { AppRoute } from '../routing';
import { AppShell } from './AppShell';

interface RenderShellOptions {
  userName?: string;
  profiles?: readonly ProfileCode[];
  route?: AppRoute;
  canManagePersons?: boolean;
  canManagePermissions?: boolean;
  canViewAudit?: boolean;
  canManageDesignSystem?: boolean;
  onNavigate?: (route: AppRoute) => void;
  onLogout?: () => void;
}

function precedes(first: Element | null, second: Node): boolean {
  return (
    first !== null &&
    (first.compareDocumentPosition(second) & Node.DOCUMENT_POSITION_FOLLOWING) !== 0
  );
}

const DEFAULT_SHELL_OPTIONS: Required<RenderShellOptions> = {
  userName: 'Marie Dupont',
  profiles: ['ADMINISTRATEUR', 'ELEVE_ADHERENT'],
  route: { name: 'dashboard' },
  canManagePersons: true,
  canManagePermissions: true,
  canViewAudit: true,
  canManageDesignSystem: true,
  onNavigate: vi.fn<(route: AppRoute) => void>(),
  onLogout: vi.fn<() => void>(),
};

function renderShell(options: RenderShellOptions = {}) {
  const {
    userName,
    profiles,
    route,
    canManagePersons,
    canManagePermissions,
    canViewAudit,
    canManageDesignSystem,
    onNavigate,
    onLogout,
  } = { ...DEFAULT_SHELL_OPTIONS, ...options };
  return render(
    <PreferencesProvider>
      <AppShell
        userName={userName}
        profiles={profiles}
        profileDetails={profileDetailsFor(profiles)}
        route={route}
        onNavigate={onNavigate}
        onLogout={onLogout}
        canManagePersons={canManagePersons}
        canManagePermissions={canManagePermissions}
        canViewAudit={canViewAudit}
        canManageDesignSystem={canManageDesignSystem}
      >
        <h2>Contenu de la page</h2>
      </AppShell>
    </PreferencesProvider>,
  );
}

beforeEach(() => {
  window.localStorage.clear();
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('AppShell', () => {
  it('affiche la marque, la navigation groupée, l’état actif et la carte utilisateur', () => {
    renderShell();

    expect(screen.getByRole('heading', { level: 1, name: 'Unify' })).toBeInTheDocument();
    const navigation = screen.getByRole('navigation', { name: 'Navigation principale' });
    expect(within(navigation).getByText('Espace')).toBeInTheDocument();
    expect(within(navigation).getByText('Administration')).toBeInTheDocument();

    const dashboardLink = within(navigation).getByRole('link', { name: 'Tableau de bord' });
    expect(dashboardLink).toHaveAttribute('aria-current', 'page');
    expect(dashboardLink).toHaveAttribute('href', '/');
    expect(within(navigation).getByRole('link', { name: 'Profil' })).toHaveAttribute(
      'href',
      '/profil',
    );
    expect(within(navigation).getByRole('link', { name: 'Personnes' })).toHaveAttribute(
      'href',
      '/personnes',
    );
    expect(
      within(navigation).getByRole('link', { name: 'Matrice des permissions' }),
    ).toHaveAttribute('href', '/permissions');
    expect(within(navigation).getByRole('link', { name: 'Journal d’audit' })).toHaveAttribute(
      'href',
      '/audit',
    );
    expect(within(navigation).getByRole('link', { name: 'Design system' })).toHaveAttribute(
      'href',
      '/administration/design-system',
    );

    expect(screen.getByText('MD')).toBeInTheDocument();
    expect(screen.getByText('Marie Dupont')).toBeInTheDocument();
    const profileBadges = screen.getByRole('list', { name: 'Profils du Compte utilisateur' });
    expect(within(profileBadges).getByText('Administrateur')).toBeInTheDocument();
    expect(within(profileBadges).getByText('Élève / Adhérent')).toBeInTheDocument();

    const banner = screen.getByRole('banner');
    expect(within(banner).getByText('Tableau de bord')).toBeInTheDocument();
    expect(within(banner).getByLabelText('Langue')).toBeInTheDocument();
    expect(
      within(banner).getByRole('button', { name: 'Passer au thème sombre' }),
    ).toBeInTheDocument();
    expect(within(banner).getByRole('button', { name: 'Se déconnecter' })).toBeInTheDocument();
    expect(screen.getByRole('main')).toHaveAttribute('id', 'contenu');
    expect(
      screen.getByRole('heading', { level: 2, name: 'Contenu de la page' }),
    ).toBeInTheDocument();
  }, 30_000);

  it('place la carte utilisateur et le bouton de réduction en haut de la barre latérale', () => {
    renderShell();

    const sidebar = document.querySelector<HTMLElement>('[data-slot="app-sidebar"]');
    if (sidebar === null) {
      throw new Error('Barre latérale introuvable');
    }
    const userCard = sidebar.querySelector('[data-slot="user-card"]');
    const navigation = within(sidebar).getByRole('navigation', {
      name: 'Navigation principale',
    });
    const collapseButton = screen.getByRole('button', { name: 'Réduire la navigation' });

    if (userCard === null) {
      throw new Error('Carte utilisateur introuvable');
    }
    expect(precedes(collapseButton, userCard)).toBe(true);
    expect(precedes(userCard, navigation)).toBe(true);
    expect(precedes(collapseButton, navigation)).toBe(true);
  }, 30_000);

  it('navigue au clic simple et déclenche la déconnexion', () => {
    const onNavigate = vi.fn<(route: AppRoute) => void>();
    const onLogout = vi.fn<() => void>();
    renderShell({ onNavigate, onLogout });

    const navigation = screen.getByRole('navigation', { name: 'Navigation principale' });
    fireEvent.click(within(navigation).getByRole('link', { name: 'Profil' }));
    expect(onNavigate).toHaveBeenCalledWith({ name: 'profile' });

    fireEvent.click(within(navigation).getByRole('link', { name: 'Tableau de bord' }), {
      ctrlKey: true,
    });
    expect(onNavigate).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: 'Se déconnecter' }));
    expect(onLogout).toHaveBeenCalledOnce();
  }, 30_000);

  it('marque le lien Personnes comme actif sur ses sous-routes et signale la page courante dans la barre supérieure', () => {
    renderShell({ route: { name: 'person-detail', personId: 'person-1' } });

    const navigation = screen.getByRole('navigation', { name: 'Navigation principale' });
    expect(within(navigation).getByRole('link', { name: 'Personnes' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(within(navigation).getByRole('link', { name: 'Tableau de bord' })).not.toHaveAttribute(
      'aria-current',
    );
    expect(
      within(screen.getByRole('banner')).getByText('Fiche de la Personne'),
    ).toBeInTheDocument();
  }, 30_000);

  it('masque la section Administration sans permission', () => {
    renderShell({
      profiles: ['ELEVE_ADHERENT'],
      canManagePersons: false,
      canManagePermissions: false,
      canViewAudit: false,
      canManageDesignSystem: false,
    });

    const navigation = screen.getByRole('navigation', { name: 'Navigation principale' });
    expect(within(navigation).queryByText('Administration')).not.toBeInTheDocument();
    expect(within(navigation).queryByRole('link', { name: 'Personnes' })).not.toBeInTheDocument();
    expect(
      within(navigation).queryByRole('link', { name: 'Matrice des permissions' }),
    ).not.toBeInTheDocument();
    expect(
      within(navigation).queryByRole('link', { name: 'Journal d’audit' }),
    ).not.toBeInTheDocument();
    expect(
      within(navigation).queryByRole('link', { name: 'Design system' }),
    ).not.toBeInTheDocument();
    expect(within(navigation).getByRole('link', { name: 'Tableau de bord' })).toBeInTheDocument();
    expect(within(navigation).getByRole('link', { name: 'Profil' })).toBeInTheDocument();
  }, 30_000);

  it('replie la barre latérale en rail d’icônes tout en conservant les noms accessibles', async () => {
    const user = userEvent.setup();
    renderShell();

    const collapseButton = screen.getByRole('button', { name: 'Réduire la navigation' });
    expect(collapseButton).toHaveAttribute('aria-expanded', 'true');

    await user.click(collapseButton);

    const expandButton = screen.getByRole('button', { name: 'Déplier la navigation' });
    expect(expandButton).toHaveAttribute('aria-expanded', 'false');
    expect(document.querySelector('[data-slot="app-sidebar"]')).toHaveAttribute(
      'data-collapsed',
      'true',
    );
    const navigation = screen.getByRole('navigation', { name: 'Navigation principale' });
    expect(within(navigation).getByRole('link', { name: 'Tableau de bord' })).toBeInTheDocument();
    expect(within(navigation).getByRole('link', { name: 'Profil' })).toBeInTheDocument();
    expect(within(navigation).getByRole('link', { name: 'Personnes' })).toBeInTheDocument();
    expect(screen.getByText('MD')).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1, name: 'Unify' })).toBeInTheDocument();

    await user.click(expandButton);
    expect(screen.getByRole('button', { name: 'Réduire la navigation' })).toHaveAttribute(
      'aria-expanded',
      'true',
    );
  }, 30_000);

  it('ouvre la navigation dans une feuille mobile, navigue puis referme', async () => {
    const user = userEvent.setup();
    const onNavigate = vi.fn<(route: AppRoute) => void>();
    renderShell({ onNavigate });

    const menuButton = screen.getByRole('button', { name: 'Ouvrir le menu' });
    await user.click(menuButton);

    const dialog = await screen.findByRole('dialog');
    const mobileNavigation = within(dialog).getByRole('navigation', {
      name: 'Navigation principale',
    });
    const mobileUserCard = dialog.querySelector('[data-slot="user-card"]');
    expect(mobileUserCard).not.toBeNull();
    expect(precedes(mobileUserCard, mobileNavigation)).toBe(true);
    expect(within(mobileNavigation).getByRole('link', { name: 'Tableau de bord' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    const ids = Array.from(document.querySelectorAll('[id]')).map((element) => element.id);
    expect(new Set(ids).size).toBe(ids.length);
    expect(screen.getAllByRole('heading', { level: 1, name: 'Unify' })).toHaveLength(1);

    await user.click(within(mobileNavigation).getByRole('link', { name: 'Profil' }));
    expect(onNavigate).toHaveBeenCalledWith({ name: 'profile' });
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  }, 30_000);

  it('referme la feuille mobile avec Échap et restitue le focus au bouton de menu', async () => {
    const user = userEvent.setup();
    renderShell();

    const menuButton = screen.getByRole('button', { name: 'Ouvrir le menu' });
    await user.click(menuButton);
    expect(await screen.findByRole('dialog')).toBeInTheDocument();

    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(menuButton).toHaveFocus();
  }, 30_000);

  it('retombe sur les codes de Profils si les métadonnées sont indisponibles', () => {
    render(
      <PreferencesProvider>
        <AppShell
          userName="Marie Dupont"
          profiles={['INTERVENANT', 'ELEVE_ADHERENT']}
          route={{ name: 'dashboard' }}
          onNavigate={vi.fn()}
          onLogout={vi.fn()}
          canManagePersons
          canManagePermissions
          canViewAudit
          canManageDesignSystem
        >
          <p>Contenu</p>
        </AppShell>
      </PreferencesProvider>,
    );

    const profileBadges = screen.getByRole('list', { name: 'Profils du Compte utilisateur' });
    expect(within(profileBadges).getByText('INTERVENANT')).toBeInTheDocument();
    expect(within(profileBadges).getByText('ELEVE_ADHERENT')).toBeInTheDocument();
  }, 30_000);

  it('localise la navigation et les libellés de la coquille en arabe RTL', () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    renderShell();

    expect(document.documentElement.dir).toBe('rtl');
    const navigation = screen.getByRole('navigation', { name: 'التنقل الرئيسي' });
    expect(within(navigation).getByText('المساحة')).toBeInTheDocument();
    expect(within(navigation).getByText('الإدارة')).toBeInTheDocument();
    expect(within(navigation).getByRole('link', { name: 'لوحة التحكم' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    expect(screen.getByRole('button', { name: 'فتح القائمة' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'طيّ التنقل' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'تسجيل الخروج' })).toBeInTheDocument();
  }, 30_000);
});

describe('initiales de la carte utilisateur', () => {
  it('dérive les initiales du nom et gère les noms courts ou vides', () => {
    const { rerender } = renderShell({ userName: 'Camille Martin' });
    expect(screen.getByText('CM')).toBeInTheDocument();

    rerender(
      <PreferencesProvider>
        <AppShell
          userName="Camille"
          profiles={[]}
          route={{ name: 'dashboard' }}
          onNavigate={vi.fn()}
          onLogout={vi.fn()}
          canManagePersons={false}
          canManagePermissions={false}
          canViewAudit={false}
          canManageDesignSystem={false}
        >
          <p>Contenu</p>
        </AppShell>
      </PreferencesProvider>,
    );
    expect(screen.getByText('C')).toBeInTheDocument();

    rerender(
      <PreferencesProvider>
        <AppShell
          userName="   "
          profiles={[]}
          route={{ name: 'dashboard' }}
          onNavigate={vi.fn()}
          onLogout={vi.fn()}
          canManagePersons={false}
          canManagePermissions={false}
          canViewAudit={false}
          canManageDesignSystem={false}
        >
          <p>Contenu</p>
        </AppShell>
      </PreferencesProvider>,
    );
    expect(screen.getByText('?')).toBeInTheDocument();
  }, 30_000);
});
