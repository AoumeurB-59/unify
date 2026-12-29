import { render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import type { ProfileApi, EffectivePermission } from './api/profile';
import { LANGUAGE_STORAGE_KEY } from './i18n/translations';
import {
  TEST_PERSON,
  makeAuditApi,
  makeAuth,
  makeDesignSystemApi,
  makeLoginHistoryApi,
  makePermissionMatrixApi,
  makePersonApi,
  makeProfile,
  makeProfileApi,
  makeUserAccountApi,
} from './test/fixtures';

const CUSTOM_PROFILE_DETAILS = {
  code: 'PROFIL_PERSONNALISE',
  nameFr: 'Profil personnalisé',
  nameAr: 'ملف مخصص',
  nameEn: 'Custom profile',
  descriptionFr: 'Description personnalisée',
  descriptionAr: 'وصف مخصص',
  descriptionEn: 'Custom description',
  color: 'info' as const,
};

const USER = {
  email: 'custom@example.test',
  name: 'Custom User',
  accessToken: 'jeton-test',
  expiresAt: null,
};

const ADMIN_HREFS = [
  '/personnes',
  '/permissions',
  '/profils',
  '/audit',
  '/administration/design-system',
];

function perm(
  module: string,
  feature: string,
  action: EffectivePermission['action'],
): EffectivePermission {
  return { module, feature, action };
}

interface RenderOptions {
  profileApi?: ProfileApi;
  personApi?: ReturnType<typeof makePersonApi>;
  accountApi?: ReturnType<typeof makeUserAccountApi>;
  permissionApi?: ReturnType<typeof makePermissionMatrixApi>;
  auditApi?: ReturnType<typeof makeAuditApi>;
  designSystemApi?: ReturnType<typeof makeDesignSystemApi>;
}

function renderAppAt(
  path: string,
  effectivePermissions: EffectivePermission[],
  options: RenderOptions = {},
) {
  window.history.replaceState({}, '', path);
  const profile = makeProfile({
    profiles: ['PROFIL_PERSONNALISE'],
    effectivePermissions,
    profileDetails: [CUSTOM_PROFILE_DETAILS],
  });
  const profileApi = options.profileApi ?? makeProfileApi(profile);
  vi.mocked(profileApi.getMyProfile).mockResolvedValue(profile);
  return render(
    <App
      auth={makeAuth({
        restoreSession: vi.fn().mockResolvedValue({ user: USER, expired: false }),
        getCurrentUser: vi.fn().mockResolvedValue(USER),
      })}
      profileApi={profileApi}
      personApi={options.personApi ?? makePersonApi()}
      accountApi={options.accountApi ?? makeUserAccountApi()}
      permissionApi={options.permissionApi ?? makePermissionMatrixApi()}
      auditApi={options.auditApi ?? makeAuditApi()}
      loginHistoryApi={makeLoginHistoryApi()}
      designSystemApi={options.designSystemApi ?? makeDesignSystemApi()}
    />,
  );
}

function adminLinkHrefs(): string[] {
  const navigation = screen.getByRole('navigation', { name: 'Navigation principale' });
  return within(navigation)
    .getAllByRole('link')
    .map((link) => link.getAttribute('href') ?? '')
    .filter((href) => ADMIN_HREFS.includes(href));
}

beforeEach(() => {
  window.localStorage.clear();
  window.history.replaceState({}, '', '/');
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('navigation et routes pilotées par les permissions effectives', () => {
  it('un Compte utilisateur sans permission ne voit que son espace et accède au tableau de bord et au profil', async () => {
    const personApi = makePersonApi();
    const view = renderAppAt('/', [], { personApi });

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' }),
    ).toBeInTheDocument();
    const navigation = screen.getByRole('navigation', { name: 'Navigation principale' });
    expect(within(navigation).queryByText('Administration')).not.toBeInTheDocument();
    expect(adminLinkHrefs()).toEqual([]);
    expect(within(navigation).getByRole('link', { name: 'Tableau de bord' })).toBeInTheDocument();
    expect(within(navigation).getByRole('link', { name: 'Profil' })).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 4, name: 'Profil personnalisé' }),
    ).toBeInTheDocument();
    expect(personApi.listPersons).not.toHaveBeenCalled();
    view.unmount();

    renderAppAt('/profil', []);
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Mon profil' }),
    ).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  }, 20_000);

  it.each<[string, string, string]>([
    ['/personnes', 'Accès refusé. Cette section est réservée aux administrateurs.', 'personApi'],
    [
      '/personnes/nouvelle',
      'Accès refusé. Cette section est réservée aux administrateurs.',
      'personApi',
    ],
    [
      `/personnes/${TEST_PERSON.id}`,
      'Accès refusé. Cette section est réservée aux administrateurs.',
      'personApi',
    ],
    [
      '/permissions',
      'Accès refusé. Cette section est réservée aux administrateurs.',
      'permissionApi',
    ],
    [
      '/profils',
      'Accès refusé. La gestion des Profils est réservée aux administrateurs.',
      'profileApi',
    ],
    ['/audit', 'Accès refusé. Le journal d’audit est réservé aux administrateurs.', 'auditApi'],
    [
      '/administration/design-system',
      'Accès refusé. La gestion des thèmes est réservée aux administrateurs.',
      'designSystemApi',
    ],
  ])(
    'affiche le panneau d’accès refusé sur la route %s sans permission de lecture',
    async (path, expectedMessage, apiName) => {
      const personApi = makePersonApi();
      const accountApi = makeUserAccountApi();
      const permissionApi = makePermissionMatrixApi();
      const auditApi = makeAuditApi();
      const designSystemApi = makeDesignSystemApi();
      const profileApi = makeProfileApi();

      const view = renderAppAt(path, [], {
        profileApi,
        personApi,
        accountApi,
        permissionApi,
        auditApi,
        designSystemApi,
      });

      expect(await screen.findByRole('alert')).toHaveTextContent(expectedMessage);
      expect(screen.queryByRole('heading', { level: 2 })).not.toBeInTheDocument();
      if (apiName === 'personApi') {
        expect(personApi.listPersons).not.toHaveBeenCalled();
        expect(personApi.getPerson).not.toHaveBeenCalled();
      } else if (apiName === 'permissionApi') {
        expect(permissionApi.getMatrix).not.toHaveBeenCalled();
      } else if (apiName === 'profileApi') {
        expect(profileApi.listProfiles).not.toHaveBeenCalled();
      } else if (apiName === 'auditApi') {
        expect(auditApi.listAuditEntries).not.toHaveBeenCalled();
      } else {
        expect(designSystemApi.listThemes).not.toHaveBeenCalled();
      }
      view.unmount();
    },
    15_000,
  );

  it.each<[string, string, EffectivePermission, string]>([
    ['Personnes', '/personnes', perm('person', 'person', 'READ'), 'person/person/READ'],
    ['Personnes', '/personnes', perm('identity', 'account', 'READ'), 'identity/account/READ'],
    [
      'Matrice des permissions',
      '/permissions',
      perm('identity', 'permission-matrix', 'READ'),
      'identity/permission-matrix/READ',
    ],
    ['Profils', '/profils', perm('identity', 'profile', 'READ'), 'identity/profile/READ'],
    ['Journal d’audit', '/audit', perm('identity', 'audit', 'READ'), 'identity/audit/READ'],
    [
      'Design system',
      '/administration/design-system',
      perm('identity', 'design-system', 'READ'),
      'identity/design-system/READ',
    ],
  ])(
    'affiche uniquement l’entrée %s avec la permission %s',
    async (linkName, href, effectivePermission, permissionLabel) => {
      expect(permissionLabel).toBe(
        `${effectivePermission.module}/${effectivePermission.feature}/${effectivePermission.action}`,
      );
      const view = renderAppAt('/', [effectivePermission]);
      await screen.findByRole('heading', { level: 2, name: 'Tableau de bord' });

      const navigation = screen.getByRole('navigation', { name: 'Navigation principale' });
      expect(within(navigation).getByText('Administration')).toBeInTheDocument();
      expect(within(navigation).getByRole('link', { name: linkName })).toHaveAttribute(
        'href',
        href,
      );
      expect(adminLinkHrefs()).toEqual([href]);
      view.unmount();
    },
    15_000,
  );
});

describe('un Profil personnalisé accède aux écrans et actions autorisés', () => {
  it('avec identity/design-system/READ seul, voit l’écran sans actions ; avec UPDATE, voit les actions', async () => {
    const designSystemApi = makeDesignSystemApi();
    const readOnly = renderAppAt(
      '/administration/design-system',
      [perm('identity', 'design-system', 'READ')],
      { designSystemApi },
    );

    expect(
      await screen.findByRole('heading', { level: 2, name: 'Design system' }),
    ).toBeInTheDocument();
    expect(
      await screen.findByRole('table', { name: 'Thèmes du design system' }),
    ).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Importer un thème' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Supprimer le thème/ })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /^Définir par défaut le thème/ }),
    ).not.toBeInTheDocument();
    expect(designSystemApi.listThemes).toHaveBeenCalledWith(USER.accessToken);
    readOnly.unmount();

    const designSystemApiEditable = makeDesignSystemApi();
    renderAppAt(
      '/administration/design-system',
      [perm('identity', 'design-system', 'READ'), perm('identity', 'design-system', 'UPDATE')],
      { designSystemApi: designSystemApiEditable },
    );

    expect(await screen.findByRole('heading', { name: 'Importer un thème' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Importer une police' })).toBeInTheDocument();
    expect(
      screen.getAllByRole('button', { name: /^Définir par défaut le thème/ }).length,
    ).toBeGreaterThan(0);
    expect(screen.getAllByRole('button', { name: /^Supprimer le thème/ }).length).toBeGreaterThan(
      0,
    );
  }, 25_000);

  it('avec identity/profile/READ voit l’écran Profils ; CREATE/UPDATE/DELETE commandent les actions', async () => {
    const readOnlyProfileApi = makeProfileApi();
    const readOnly = renderAppAt('/profils', [perm('identity', 'profile', 'READ')], {
      profileApi: readOnlyProfileApi,
    });

    expect(await screen.findByRole('table', { name: 'Liste des Profils' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Créer un Profil' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Modifier le Profil/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Supprimer le Profil/ })).not.toBeInTheDocument();
    readOnly.unmount();

    const profileApi = makeProfileApi();
    renderAppAt(
      '/profils',
      [
        perm('identity', 'profile', 'READ'),
        perm('identity', 'profile', 'UPDATE'),
        perm('identity', 'profile', 'CREATE'),
        perm('identity', 'profile', 'DELETE'),
      ],
      { profileApi },
    );
    expect(await screen.findByRole('table', { name: 'Liste des Profils' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Créer un Profil' })).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: 'Modifier le Profil Intervenant' }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Supprimer le Profil Administrateur' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Modifier le Profil Administrateur' }),
    ).not.toBeInTheDocument();
  }, 25_000);

  it('sur Personnes, CREATE commande le bouton et l’accès direct à la création', async () => {
    const personApi = makePersonApi();
    const readOnly = renderAppAt('/personnes', [perm('person', 'person', 'READ')], {
      personApi,
    });
    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Créer une Personne' })).not.toBeInTheDocument();
    readOnly.unmount();

    const deniedCreate = renderAppAt('/personnes/nouvelle', [perm('person', 'person', 'READ')], {
      personApi,
    });
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Cette section est réservée aux administrateurs.',
    );
    expect(
      screen.queryByRole('heading', { level: 2, name: 'Créer une Personne' }),
    ).not.toBeInTheDocument();
    deniedCreate.unmount();

    renderAppAt(
      '/personnes/nouvelle',
      [perm('person', 'person', 'READ'), perm('person', 'person', 'CREATE')],
      { personApi },
    );
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Créer une Personne' }),
    ).toBeInTheDocument();
  }, 25_000);

  it('sur le détail de la Personne, les permissions Personne et Compte utilisateur pilotent chaque action', async () => {
    const personApi = makePersonApi();
    const accountApi = makeUserAccountApi();
    const profileApi = makeProfileApi();
    const view = renderAppAt(
      `/personnes/${TEST_PERSON.id}`,
      [
        perm('person', 'person', 'READ'),
        perm('person', 'person', 'UPDATE'),
        perm('identity', 'account', 'READ'),
        perm('identity', 'account', 'UPDATE'),
      ],
      { personApi, accountApi, profileApi },
    );

    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Modifier la Personne' })).toBeInTheDocument();
    expect(
      await screen.findByRole('button', { name: 'Désactiver le Compte utilisateur' }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Anonymiser la Personne (RGPD)' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Supprimer le Compte utilisateur' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 4, name: 'Inviter un Compte utilisateur' }),
    ).not.toBeInTheDocument();
    view.unmount();

    renderAppAt(
      `/personnes/${TEST_PERSON.id}`,
      [
        perm('person', 'person', 'READ'),
        perm('person', 'person', 'DELETE'),
        perm('identity', 'account', 'READ'),
        perm('identity', 'account', 'CREATE'),
        perm('identity', 'account', 'DELETE'),
      ],
      { personApi, accountApi, profileApi },
    );
    expect(
      await screen.findByRole('button', { name: 'Anonymiser la Personne (RGPD)' }),
    ).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Modifier la Personne' })).not.toBeInTheDocument();
    expect(
      await screen.findByRole('button', { name: 'Supprimer le Compte utilisateur' }),
    ).toBeInTheDocument();
    expect(screen.queryByLabelText('Profil à attribuer')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Renvoyer l’invitation' })).not.toBeInTheDocument();
  }, 30_000);

  it('affiche la navigation localisée en arabe RTL et en anglais LTR avec les accents accessibles', async () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    const arabic = renderAppAt('/', [
      perm('identity', 'profile', 'READ'),
      perm('identity', 'design-system', 'READ'),
    ]);
    expect(
      await screen.findByRole('heading', { level: 2, name: 'لوحة التحكم' }),
    ).toBeInTheDocument();
    expect(document.documentElement.dir).toBe('rtl');
    const arabicNav = screen.getByRole('navigation', { name: 'التنقل الرئيسي' });
    expect(within(arabicNav).getByRole('link', { name: 'الملفات الشخصية' })).toHaveAttribute(
      'href',
      '/profils',
    );
    expect(within(arabicNav).getByRole('link', { name: 'نظام التصميم' })).toHaveAttribute(
      'href',
      '/administration/design-system',
    );
    expect(within(arabicNav).queryByRole('link', { name: 'الأشخاص' })).not.toBeInTheDocument();
    arabic.unmount();

    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'en');
    renderAppAt('/', [perm('identity', 'profile', 'READ')]);
    expect(await screen.findByRole('heading', { level: 2, name: 'Dashboard' })).toBeInTheDocument();
    expect(document.documentElement.lang).toBe('en');
    expect(document.documentElement.dir).toBe('ltr');
    const englishNav = screen.getByRole('navigation', { name: 'Main navigation' });
    expect(within(englishNav).getByRole('link', { name: 'Profiles' })).toHaveAttribute(
      'href',
      '/profils',
    );
    expect(
      within(englishNav).queryByRole('link', { name: 'Design system' }),
    ).not.toBeInTheDocument();
  }, 25_000);
});
