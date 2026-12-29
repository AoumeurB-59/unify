import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProfileApiError, type ProfileApi, type ProfileCatalogEntry } from '../api/profile';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { TEST_PROFILE_CATALOG, makeProfileApi, makeProfileCatalogEntry } from '../test/fixtures';
import { ProfilesPage, type ProfilesPageProps } from './ProfilesPage';

const ACCESS_TOKEN = 'jeton-test';

const CUSTOM_ASSIGNED = makeProfileCatalogEntry({
  code: 'ACCUEIL',
  nameFr: 'Accueil',
  nameAr: 'استقبال',
  nameEn: 'Welcome',
  descriptionFr: 'Accueil des adhérents',
  descriptionAr: null,
  descriptionEn: 'Member reception',
  color: 'info',
  mfaRequired: true,
  builtIn: false,
  immutable: false,
  accountCount: 2,
});

const CUSTOM_FREE = makeProfileCatalogEntry({
  code: 'BENEVOLES',
  nameFr: 'Bénévoles',
  nameAr: 'متطوعون',
  nameEn: 'Volunteers',
  color: 'success',
  mfaRequired: false,
  builtIn: false,
  immutable: false,
  accountCount: 0,
});

const CATALOG: ProfileCatalogEntry[] = [...TEST_PROFILE_CATALOG, CUSTOM_ASSIGNED, CUSTOM_FREE];

interface RenderOptions {
  catalog?: ProfileCatalogEntry[] | null;
  profileApi?: ProfileApi;
  language?: 'fr' | 'ar' | 'en';
  canCreate?: boolean;
  canUpdate?: boolean;
  canDelete?: boolean;
}

function renderProfiles({
  catalog = CATALOG,
  profileApi = makeProfileApi(),
  language = 'fr',
  canCreate = true,
  canUpdate = true,
  canDelete = true,
}: RenderOptions = {}) {
  if (catalog !== null) {
    vi.mocked(profileApi.listProfiles).mockResolvedValue(catalog);
  }
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  const props: ProfilesPageProps = {
    profileApi,
    accessToken: ACCESS_TOKEN,
    canCreate,
    canUpdate,
    canDelete,
  };
  render(
    <PreferencesProvider>
      <ProfilesPage {...props} />
    </PreferencesProvider>,
  );
  return { profileApi };
}

function rowFor(code: string): HTMLElement {
  const cell = screen.getByText(code);
  const row = cell.closest('tr');
  if (row === null) {
    throw new Error(`Ligne introuvable pour ${code}`);
  }
  return row;
}

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('ProfilesPage en français', () => {
  it('affiche les Profils avec badge, noms, couleur, MFA, compteurs et garde-fous', async () => {
    renderProfiles();

    expect(screen.getByRole('heading', { level: 2, name: 'Profils' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Créer un Profil' })).toBeInTheDocument();
    const table = await screen.findByRole('table', { name: 'Liste des Profils' });
    expect(within(table).getByRole('columnheader', { name: 'Profil' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'Noms' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'Couleur' })).toBeInTheDocument();
    expect(
      within(table).getByRole('columnheader', { name: 'MFA obligatoire' }),
    ).toBeInTheDocument();
    expect(
      within(table).getByRole('columnheader', { name: 'Comptes utilisateur' }),
    ).toBeInTheDocument();

    const adminRow = rowFor('ADMINISTRATEUR');
    expect(within(adminRow).getByText('Lecture seule')).toBeInTheDocument();
    expect(within(adminRow).getByText('Primaire')).toBeInTheDocument();
    expect(within(adminRow).getByText('Oui')).toBeInTheDocument();
    expect(within(adminRow).queryByRole('button')).not.toBeInTheDocument();

    const intervenantRow = rowFor('INTERVENANT');
    expect(
      within(intervenantRow).getByRole('button', { name: 'Modifier le Profil Intervenant' }),
    ).toBeInTheDocument();
    expect(
      within(intervenantRow).queryByRole('button', { name: /Supprimer/ }),
    ).not.toBeInTheDocument();

    const accueilRow = rowFor('ACCUEIL');
    const accueilBadge = within(accueilRow).getAllByText('Accueil')[0];
    if (accueilBadge === undefined) {
      throw new Error('Badge Accueil introuvable');
    }
    expect(accueilBadge.closest('[data-slot="badge"]')?.className).toContain('text-info');
    expect(within(accueilRow).getByText('Information')).toBeInTheDocument();
    expect(within(accueilRow).getByText('استقبال')).toBeInTheDocument();
    expect(
      within(accueilRow).getByRole('button', { name: 'Supprimer le Profil Accueil' }),
    ).toBeDisabled();
    expect(
      within(accueilRow).getByText(
        'Ce Profil est porté par 2 Compte(s) utilisateur : retirez-le d’abord avant de pouvoir le supprimer.',
      ),
    ).toBeInTheDocument();

    const freeRow = rowFor('BENEVOLES');
    expect(
      within(freeRow).getByRole('button', { name: 'Supprimer le Profil Bénévoles' }),
    ).toBeEnabled();
    expect(within(freeRow).getByText('Non')).toBeInTheDocument();
    expect(within(freeRow).getByText('Succès')).toBeInTheDocument();
  }, 15_000);

  it('crée un Profil via le formulaire trilingue avec normalisation et MFA', async () => {
    const profileApi = makeProfileApi();
    vi.mocked(profileApi.createProfile).mockImplementation((_token, input) =>
      Promise.resolve(makeProfileCatalogEntry({ code: 'NOUVEAU_PROFIL', ...input })),
    );
    renderProfiles({ profileApi });

    await screen.findByRole('table', { name: 'Liste des Profils' });
    fireEvent.click(screen.getByRole('button', { name: 'Créer un Profil' }));
    expect(screen.getByRole('heading', { level: 3, name: 'Créer un Profil' })).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Nom (français)'), {
      target: { value: '  Nouveau profil  ' },
    });
    fireEvent.change(screen.getByLabelText('Nom (arabe)'), {
      target: { value: '  ملف جديد  ' },
    });
    fireEvent.change(screen.getByLabelText('Nom (anglais)'), {
      target: { value: '  New profile  ' },
    });
    fireEvent.change(screen.getByLabelText('Description (français)'), {
      target: { value: '  Une description  ' },
    });
    fireEvent.change(screen.getByLabelText('Description (arabe)'), {
      target: { value: '   ' },
    });
    fireEvent.change(screen.getByLabelText('Description (anglais)'), {
      target: { value: '' },
    });
    fireEvent.change(screen.getByLabelText('Couleur'), { target: { value: 'warning' } });
    fireEvent.click(screen.getByLabelText('MFA obligatoire'));
    fireEvent.click(screen.getByRole('button', { name: 'Créer le Profil' }));

    await waitFor(() => {
      expect(profileApi.createProfile).toHaveBeenCalledWith(ACCESS_TOKEN, {
        nameFr: 'Nouveau profil',
        nameAr: 'ملف جديد',
        nameEn: 'New profile',
        descriptionFr: 'Une description',
        descriptionAr: null,
        descriptionEn: null,
        color: 'warning',
        mfaRequired: false,
      });
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Profil créé.');
    expect(await screen.findByText('NOUVEAU_PROFIL')).toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 3, name: 'Créer un Profil' }),
    ).not.toBeInTheDocument();
  }, 15_000);

  it('valide localement puis affiche les erreurs serveur par champ', async () => {
    const profileApi = makeProfileApi();
    const createProfile = vi.fn<ProfileApi['createProfile']>().mockRejectedValue(
      new ProfileApiError(400, 'Champs invalides.', 'VALIDATION_ERROR', [
        { field: 'nameFr', code: 'NAME_ALREADY_EXISTS' },
        { field: 'descriptionEn', code: 'TOO_LONG' },
      ]),
    );
    vi.mocked(profileApi.createProfile).mockImplementation(createProfile);
    renderProfiles({ profileApi });

    await screen.findByRole('table', { name: 'Liste des Profils' });
    fireEvent.click(screen.getByRole('button', { name: 'Créer un Profil' }));
    fireEvent.click(screen.getByRole('button', { name: 'Créer le Profil' }));

    expect(createProfile).not.toHaveBeenCalled();
    expect(screen.getAllByText('Ce champ est obligatoire.')).toHaveLength(3);

    fireEvent.change(screen.getByLabelText('Nom (français)'), {
      target: { value: 'x'.repeat(81) },
    });
    fireEvent.change(screen.getByLabelText('Nom (arabe)'), { target: { value: 'اسم' } });
    fireEvent.change(screen.getByLabelText('Nom (anglais)'), { target: { value: 'Name' } });
    fireEvent.change(screen.getByLabelText('Description (français)'), {
      target: { value: 'd'.repeat(501) },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Créer le Profil' }));
    expect(createProfile).not.toHaveBeenCalled();
    expect(screen.getAllByText('Ce champ dépasse la longueur maximale autorisée.')).toHaveLength(2);

    fireEvent.change(screen.getByLabelText('Nom (français)'), {
      target: { value: 'Nom valide' },
    });
    fireEvent.change(screen.getByLabelText('Description (français)'), {
      target: { value: 'Description valide' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Créer le Profil' }));

    expect(
      await screen.findByText('Ce nom est déjà utilisé par un autre Profil.'),
    ).toBeInTheDocument();
    expect(await screen.findByRole('alert')).toHaveTextContent('Certains champs sont invalides.');
    expect(createProfile).toHaveBeenCalledTimes(1);

    fireEvent.change(screen.getByLabelText('Nom (français)'), {
      target: { value: 'Autre nom' },
    });
    expect(
      screen.queryByText('Ce nom est déjà utilisé par un autre Profil.'),
    ).not.toBeInTheDocument();
  }, 15_000);

  it('modifie un Profil intégré non Administrateur sans changer son code', async () => {
    const intervenant = TEST_PROFILE_CATALOG[2];
    if (intervenant === undefined) {
      throw new Error('Fixture Intervenant absente');
    }
    const profileApi = makeProfileApi();
    vi.mocked(profileApi.updateProfile).mockImplementation((_token, code, input) =>
      Promise.resolve(makeProfileCatalogEntry({ ...intervenant, code, ...input })),
    );
    renderProfiles({ profileApi });

    await screen.findByRole('table', { name: 'Liste des Profils' });
    fireEvent.click(screen.getByRole('button', { name: 'Modifier le Profil Intervenant' }));

    expect(
      screen.getByRole('heading', { level: 3, name: 'Modifier le Profil' }),
    ).toBeInTheDocument();
    const codeInput = screen.getByLabelText('Code technique (immuable)');
    expect(codeInput).toHaveValue('INTERVENANT');
    expect(codeInput).toHaveAttribute('readonly');
    expect(screen.getByLabelText('Nom (français)')).toHaveValue('Intervenant');
    expect(screen.getByLabelText('Nom (arabe)')).toHaveValue('متدخل');
    expect(screen.getByLabelText('Nom (anglais)')).toHaveValue('Instructor');

    fireEvent.change(screen.getByLabelText('Nom (anglais)'), {
      target: { value: 'Facilitator' },
    });
    fireEvent.change(screen.getByLabelText('Couleur'), { target: { value: 'warning' } });
    fireEvent.click(screen.getByRole('button', { name: 'Enregistrer' }));

    await waitFor(() => {
      expect(profileApi.updateProfile).toHaveBeenCalledWith(ACCESS_TOKEN, 'INTERVENANT', {
        nameFr: 'Intervenant',
        nameAr: 'متدخل',
        nameEn: 'Facilitator',
        descriptionFr: null,
        descriptionAr: null,
        descriptionEn: null,
        color: 'warning',
        mfaRequired: false,
      });
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Profil mis à jour.');
  }, 15_000);

  it('supprime un Profil personnalisé non attribué après confirmation', async () => {
    const profileApi = makeProfileApi();
    renderProfiles({ profileApi });

    await screen.findByRole('table', { name: 'Liste des Profils' });
    fireEvent.click(screen.getByRole('button', { name: 'Supprimer le Profil Bénévoles' }));
    expect(
      screen.getByRole('dialog', { name: 'Confirmer la suppression du Profil' }),
    ).toHaveTextContent('Supprimer définitivement le Profil « Bénévoles »');

    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Confirmer' }));

    await waitFor(() => {
      expect(profileApi.deleteProfile).toHaveBeenCalledWith(ACCESS_TOKEN, 'BENEVOLES');
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Profil supprimé.');
    await waitFor(() => {
      expect(screen.queryByText('BENEVOLES')).not.toBeInTheDocument();
    });
  }, 15_000);

  it('signale un refus de suppression attribué renvoyé par l’API', async () => {
    const profileApi = makeProfileApi();
    vi.mocked(profileApi.deleteProfile).mockRejectedValue(
      new ProfileApiError(409, 'Conflit.', 'PROFILE_ASSIGNED'),
    );
    renderProfiles({ profileApi });

    await screen.findByRole('table', { name: 'Liste des Profils' });
    fireEvent.click(screen.getByRole('button', { name: 'Supprimer le Profil Bénévoles' }));
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Confirmer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Ce Profil est porté par au moins un Compte utilisateur et ne peut pas être supprimé.',
    );
    expect(rowFor('BENEVOLES')).toBeInTheDocument();
  }, 15_000);

  it('masque les actions selon les permissions effectives', async () => {
    renderProfiles({ canCreate: false, canUpdate: false, canDelete: false });

    await screen.findByRole('table', { name: 'Liste des Profils' });
    expect(screen.queryByRole('button', { name: 'Créer un Profil' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Modifier le Profil/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Supprimer le Profil/ })).not.toBeInTheDocument();
    expect(within(rowFor('ADMINISTRATEUR')).getByText('Lecture seule')).toBeInTheDocument();
  }, 15_000);

  it('signale un accès refusé au chargement sans proposer de nouvel essai', async () => {
    const profileApi = makeProfileApi();
    vi.mocked(profileApi.listProfiles).mockRejectedValue(
      new ProfileApiError(403, 'Accès refusé.', 'ACCESS_DENIED'),
    );
    renderProfiles({ profileApi, catalog: null });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. La gestion des Profils est réservée aux administrateurs.',
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  }, 15_000);

  it('permet de réessayer après une erreur passagère de chargement', async () => {
    const profileApi = makeProfileApi();
    vi.mocked(profileApi.listProfiles)
      .mockRejectedValueOnce(new Error('réseau'))
      .mockResolvedValueOnce(CATALOG);
    renderProfiles({ profileApi, catalog: null });

    expect(await screen.findByText('Impossible de charger les Profils.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Réessayer' }));
    expect(await screen.findByRole('table', { name: 'Liste des Profils' })).toBeInTheDocument();
  }, 15_000);
});

describe('ProfilesPage en arabe et en anglais', () => {
  it('affiche l’écran en arabe RTL avec les libellés localisés', async () => {
    renderProfiles({ language: 'ar' });

    expect(screen.getByRole('heading', { level: 2, name: 'الملفات الشخصية' })).toBeInTheDocument();
    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(screen.getByRole('button', { name: 'إنشاء ملف شخصي' })).toBeInTheDocument();
    const table = await screen.findByRole('table', { name: 'قائمة الملفات الشخصية' });
    expect(within(table).getByRole('columnheader', { name: 'الأسماء' })).toBeInTheDocument();
    expect(within(rowFor('ADMINISTRATEUR')).getByText('للقراءة فقط')).toBeInTheDocument();
    expect(
      within(rowFor('BENEVOLES')).getByRole('button', { name: 'حذف الملف الشخصي متطوعون' }),
    ).toBeEnabled();
    expect(within(rowFor('BENEVOLES')).getByText('لا')).toBeInTheDocument();
  }, 15_000);

  it('affiche l’écran en anglais avec les libellés localisés', async () => {
    renderProfiles({ language: 'en' });

    expect(screen.getByRole('heading', { level: 2, name: 'Profiles' })).toBeInTheDocument();
    expect(document.documentElement.lang).toBe('en');
    expect(document.documentElement.dir).toBe('ltr');
    expect(screen.getByRole('button', { name: 'Create profile' })).toBeInTheDocument();
    const table = await screen.findByRole('table', { name: 'Profiles list' });
    expect(within(table).getByRole('columnheader', { name: 'Names' })).toBeInTheDocument();
    expect(within(rowFor('ADMINISTRATEUR')).getByText('Read-only')).toBeInTheDocument();
    expect(
      within(rowFor('BENEVOLES')).getByRole('button', { name: 'Delete profile Volunteers' }),
    ).toBeEnabled();
    expect(within(rowFor('BENEVOLES')).getByText('No')).toBeInTheDocument();
  }, 15_000);
});
