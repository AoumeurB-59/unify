import { fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AccountApiError } from '../api/accounts';
import type { EffectivePermission } from '../api/profile';
import { PersonAccountSection } from '../components/PersonAccountSection';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { DesignSystemThemesPage } from '../pages/DesignSystemThemesPage';
import { PermissionsMatrixPage } from '../pages/PermissionsMatrixPage';
import { PersonDetailPage } from '../pages/PersonDetailPage';
import { PersonsPage } from '../pages/PersonsPage';
import {
  TEST_PERSON,
  makeDesignSystemApi,
  makePermissionMatrixApi,
  makePersonApi,
  makeProfileApi,
  makeUserAccountApi,
} from '../test/fixtures';

const ACCESS_TOKEN = 'jeton-test';

function perm(
  module: string,
  feature: string,
  action: EffectivePermission['action'],
): EffectivePermission {
  return { module, feature, action };
}

const PERSON_READ = perm('person', 'person', 'READ');
const PERSON_CREATE = perm('person', 'person', 'CREATE');
const PERSON_UPDATE = perm('person', 'person', 'UPDATE');
const PERSON_DELETE = perm('person', 'person', 'DELETE');
const ACCOUNT_CREATE = perm('identity', 'account', 'CREATE');
const ACCOUNT_UPDATE = perm('identity', 'account', 'UPDATE');
const ACCOUNT_DELETE = perm('identity', 'account', 'DELETE');
const MATRIX_UPDATE = perm('identity', 'permission-matrix', 'UPDATE');
const DESIGN_SYSTEM_UPDATE = perm('identity', 'design-system', 'UPDATE');

function renderPersons(effectivePermissions: EffectivePermission[]) {
  const onCreatePerson = vi.fn();
  const listPersons = vi.fn().mockResolvedValue({
    items: [TEST_PERSON],
    page: 0,
    size: 20,
    totalElements: 1,
    totalPages: 1,
  });
  const view = render(
    <PreferencesProvider>
      <PersonsPage
        personApi={makePersonApi({ listPersons })}
        accessToken={ACCESS_TOKEN}
        effectivePermissions={effectivePermissions}
        onOpenPerson={vi.fn()}
        onCreatePerson={onCreatePerson}
      />
    </PreferencesProvider>,
  );
  return { onCreatePerson, unmount: view.unmount };
}

function renderDetail(effectivePermissions: EffectivePermission[]) {
  render(
    <PreferencesProvider>
      <PersonDetailPage
        personApi={makePersonApi()}
        accountApi={makeUserAccountApi()}
        permissionApi={makePermissionMatrixApi()}
        profileApi={makeProfileApi()}
        accessToken={ACCESS_TOKEN}
        personId={TEST_PERSON.id}
        effectivePermissions={effectivePermissions}
        onBack={vi.fn()}
      />
    </PreferencesProvider>,
  );
}

function renderAccount(
  effectivePermissions: EffectivePermission[],
  options: { accountAbsent?: boolean } = {},
) {
  const accountApi = options.accountAbsent
    ? makeUserAccountApi({
        getAccount: vi.fn().mockRejectedValue(new AccountApiError(404, 'ACCOUNT_NOT_FOUND')),
      })
    : makeUserAccountApi();
  return render(
    <PreferencesProvider>
      <PersonAccountSection
        accountApi={accountApi}
        profileApi={makeProfileApi()}
        accessToken={ACCESS_TOKEN}
        personId={TEST_PERSON.id}
        effectivePermissions={effectivePermissions}
      />
    </PreferencesProvider>,
  );
}

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('actions pilotées par les permissions effectives — Personnes', () => {
  it('masque le bouton de création sans person/person/CREATE et l’affiche avec', async () => {
    const first = renderPersons([PERSON_READ]);
    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Créer une Personne' })).not.toBeInTheDocument();
    first.unmount();

    const second = renderPersons([PERSON_READ, PERSON_CREATE]);
    const createButton = await screen.findByRole('button', { name: 'Créer une Personne' });
    fireEvent.click(createButton);
    expect(second.onCreatePerson).toHaveBeenCalledOnce();
  }, 15_000);

  it('sur le détail de la Personne, masque modification et anonymisation sans UPDATE/DELETE et masque les actions de Compte utilisateur', async () => {
    renderDetail([PERSON_READ]);

    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Modifier la Personne' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Modifier l’e-mail' })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Anonymiser la Personne (RGPD)' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 3, name: 'Anonymisation RGPD' }),
    ).not.toBeInTheDocument();

    expect(
      await screen.findByRole('heading', { level: 3, name: 'Compte utilisateur' }),
    ).toBeInTheDocument();
    expect(await screen.findByText('Invitation en attente')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Renvoyer l’invitation' })).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Profil à attribuer')).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Retirer le Profil Intervenant' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Désactiver le Compte utilisateur' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Révoquer les sessions actives' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Supprimer le Compte utilisateur' }),
    ).not.toBeInTheDocument();
  }, 20_000);

  it('affiche modification avec person/person/UPDATE et anonymisation avec person/person/DELETE', async () => {
    const updateView = render(
      <PreferencesProvider>
        <PersonDetailPage
          personApi={makePersonApi()}
          accountApi={makeUserAccountApi()}
          profileApi={makeProfileApi()}
          accessToken={ACCESS_TOKEN}
          personId={TEST_PERSON.id}
          effectivePermissions={[PERSON_READ, PERSON_UPDATE]}
          onBack={vi.fn()}
        />
      </PreferencesProvider>,
    );
    expect(await screen.findByRole('button', { name: 'Modifier la Personne' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Modifier l’e-mail' })).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Anonymiser la Personne (RGPD)' }),
    ).not.toBeInTheDocument();
    updateView.unmount();

    renderDetail([PERSON_READ, PERSON_DELETE]);
    expect(
      await screen.findByRole('button', { name: 'Anonymiser la Personne (RGPD)' }),
    ).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Modifier la Personne' })).not.toBeInTheDocument();
  }, 20_000);
});

describe('actions pilotées par les permissions effectives — Compte utilisateur', () => {
  it('propose l’invitation uniquement avec identity/account/CREATE', async () => {
    const withoutCreate = renderAccount([perm('identity', 'account', 'READ')], {
      accountAbsent: true,
    });
    await screen.findByText(
      'Vous ne disposez pas de la permission d’inviter un Compte utilisateur.',
    );
    expect(
      screen.queryByRole('heading', { level: 4, name: 'Inviter un Compte utilisateur' }),
    ).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Envoyer l’invitation' })).not.toBeInTheDocument();
    withoutCreate.unmount();

    renderAccount([ACCOUNT_CREATE], { accountAbsent: true });
    expect(
      await screen.findByRole('heading', { level: 4, name: 'Inviter un Compte utilisateur' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Envoyer l’invitation' })).toBeInTheDocument();
  }, 15_000);

  it('affiche attribution, retrait, renvoi, désactivation et révocation uniquement avec identity/account/UPDATE', async () => {
    const readOnly = renderAccount([perm('identity', 'account', 'READ')]);
    expect(await screen.findByText('Invitation en attente')).toBeInTheDocument();
    expect(screen.queryByLabelText('Profil à attribuer')).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Retirer le Profil Intervenant' }),
    ).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Renvoyer l’invitation' })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Désactiver le Compte utilisateur' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Révoquer les sessions actives' }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Supprimer le Compte utilisateur' }),
    ).not.toBeInTheDocument();
    readOnly.unmount();

    renderAccount([perm('identity', 'account', 'READ'), ACCOUNT_UPDATE]);
    expect(await screen.findByLabelText('Profil à attribuer')).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: 'Retirer le Profil Intervenant' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Renvoyer l’invitation' })).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: 'Désactiver le Compte utilisateur' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: 'Révoquer les sessions actives' }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Supprimer le Compte utilisateur' }),
    ).not.toBeInTheDocument();
  }, 15_000);

  it('affiche la suppression uniquement avec identity/account/DELETE', async () => {
    const deleteOnly = renderAccount([perm('identity', 'account', 'READ'), ACCOUNT_DELETE]);
    expect(
      await screen.findByRole('button', { name: 'Supprimer le Compte utilisateur' }),
    ).toBeInTheDocument();
    expect(screen.queryByLabelText('Profil à attribuer')).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Désactiver le Compte utilisateur' }),
    ).not.toBeInTheDocument();
    deleteOnly.unmount();

    renderAccount([perm('identity', 'account', 'READ'), ACCOUNT_CREATE]);
    expect(await screen.findByText('Invitation en attente')).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Supprimer le Compte utilisateur' }),
    ).not.toBeInTheDocument();
  }, 15_000);
});

describe('actions pilotées par les permissions effectives — Matrice et Design system', () => {
  it('masque les boutons d’attribution et de retrait de la matrice sans identity/permission-matrix/UPDATE', async () => {
    const { unmount } = render(
      <PreferencesProvider>
        <PermissionsMatrixPage
          permissionApi={makePermissionMatrixApi()}
          profileApi={makeProfileApi()}
          accessToken={ACCESS_TOKEN}
          effectivePermissions={[perm('identity', 'permission-matrix', 'READ')]}
        />
      </PreferencesProvider>,
    );

    const table = await screen.findByRole('table', { name: 'Matrice Profil → permissions' });
    expect(
      within(table).getAllByText('Non accordée', { selector: '[data-slot="badge"]' }).length,
    ).toBeGreaterThan(0);
    expect(table.querySelectorAll('button')).toHaveLength(0);
    unmount();

    render(
      <PreferencesProvider>
        <PermissionsMatrixPage
          permissionApi={makePermissionMatrixApi()}
          profileApi={makeProfileApi()}
          accessToken={ACCESS_TOKEN}
          effectivePermissions={[perm('identity', 'permission-matrix', 'READ'), MATRIX_UPDATE]}
        />
      </PreferencesProvider>,
    );
    const editableTable = await screen.findByRole('table', {
      name: 'Matrice Profil → permissions',
    });
    expect(
      within(editableTable).getAllByRole('button', { name: /^Attribuer la permission/ }).length,
    ).toBeGreaterThan(0);
    expect(
      within(editableTable).getAllByRole('button', { name: /^Retirer la permission/ }).length,
    ).toBeGreaterThan(0);
  }, 20_000);

  it('masque imports, suppressions et définition par défaut du design system sans identity/design-system/UPDATE', async () => {
    const { unmount } = render(
      <PreferencesProvider>
        <DesignSystemThemesPage
          designSystemApi={makeDesignSystemApi()}
          accessToken={ACCESS_TOKEN}
          effectivePermissions={[perm('identity', 'design-system', 'READ')]}
        />
      </PreferencesProvider>,
    );

    expect(
      await screen.findByRole('table', { name: 'Thèmes du design system' }),
    ).toBeInTheDocument();
    expect(
      await screen.findByRole('table', { name: 'Polices du design system' }),
    ).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Importer un thème' })).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Importer une police' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Importer le thème' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Importer la police' })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /^Définir par défaut le thème/ }),
    ).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Supprimer le thème/ })).not.toBeInTheDocument();
    unmount();

    render(
      <PreferencesProvider>
        <DesignSystemThemesPage
          designSystemApi={makeDesignSystemApi()}
          accessToken={ACCESS_TOKEN}
          effectivePermissions={[perm('identity', 'design-system', 'READ'), DESIGN_SYSTEM_UPDATE]}
        />
      </PreferencesProvider>,
    );
    expect(await screen.findByRole('heading', { name: 'Importer un thème' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Importer une police' })).toBeInTheDocument();
    expect(
      screen.getAllByRole('button', { name: /^Définir par défaut le thème/ }).length,
    ).toBeGreaterThan(0);
    expect(screen.getAllByRole('button', { name: /^Supprimer le thème/ }).length).toBeGreaterThan(
      0,
    );
  }, 20_000);
});
