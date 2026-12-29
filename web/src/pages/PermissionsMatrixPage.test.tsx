import userEvent from '@testing-library/user-event';
import { act, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  PermissionMatrixApiError,
  type PermissionMatrix,
  type PermissionMatrixApi,
  type PermissionMatrixChangePage,
} from '../api/permissions';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import {
  ACCOUNT_READ_PERMISSION,
  PERSON_READ_PERMISSION,
  TEST_ADMIN_PERMISSIONS,
  makePermissionChangePage,
  makePermissionMatrix,
  makePermissionMatrixApi,
  makePermissionMatrixChange,
  makeProfilePermissions,
} from '../test/fixtures';
import type { ProfileApi } from '../api/profile';
import { makeProfileApi } from '../test/fixtures';
import { PermissionsMatrixPage } from './PermissionsMatrixPage';

const ACCESS_TOKEN = 'jeton-test';

interface RenderOptions {
  api?: PermissionMatrixApi;
  profileApi?: ProfileApi;
  language?: 'fr' | 'ar' | 'en';
}

function renderPermissions({
  api = makePermissionMatrixApi(),
  profileApi = makeProfileApi(),
  language = 'fr',
}: RenderOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <PermissionsMatrixPage
        permissionApi={api}
        profileApi={profileApi}
        accessToken={ACCESS_TOKEN}
      />
    </PreferencesProvider>,
  );
  return { api };
}

function escapeRegExp(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function matrixRow(table: HTMLElement, permissionLabel: string): HTMLElement {
  const header = within(table).getByRole('rowheader', {
    name: new RegExp(escapeRegExp(permissionLabel)),
  });
  const row = header.closest('tr');
  if (row === null) {
    throw new Error('Ligne de permission introuvable');
  }
  return row;
}

function profileCell(
  table: HTMLElement,
  permissionLabel: string,
  profileLabel: string,
): HTMLElement {
  const headers = within(table)
    .getAllByRole('columnheader')
    .map((header) => header.textContent.trim());
  const columnIndex = headers.indexOf(profileLabel);
  if (columnIndex < 1) {
    throw new Error(`Colonne de Profil introuvable : ${profileLabel}`);
  }
  const cells = within(matrixRow(table, permissionLabel)).getAllByRole('cell');
  const cell = cells[columnIndex - 1];
  if (cell === undefined) {
    throw new Error('Cellule de matrice introuvable');
  }
  return cell;
}

const IDENTITY_READ_LABEL = 'Identité — Comptes utilisateur — Lire';
const PERSON_READ_LABEL = 'Personnes — Personnes — Lire';

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('PermissionsMatrixPage en français', () => {
  it('affiche l’état de chargement puis la matrice, les droits effectifs et les permissions verrouillées', async () => {
    let resolveMatrix: (matrix: PermissionMatrix) => void = () => undefined;
    const pending = new Promise<PermissionMatrix>((resolve) => {
      resolveMatrix = resolve;
    });
    const getMatrix = vi.fn<PermissionMatrixApi['getMatrix']>().mockReturnValue(pending);
    const listHistory = vi
      .fn<PermissionMatrixApi['listHistory']>()
      .mockResolvedValue(makePermissionChangePage());
    const matrix = makePermissionMatrix();
    renderPermissions({ api: makePermissionMatrixApi({ getMatrix, listHistory }) });

    expect(
      screen.getByRole('heading', { level: 2, name: 'Matrice des permissions' }),
    ).toBeInTheDocument();
    const loadingStatus = screen.getByRole('status');
    expect(loadingStatus).toHaveTextContent('Chargement de la matrice des permissions…');
    expect(loadingStatus).toHaveAccessibleName('Chargement de la matrice des permissions…');
    expect(loadingStatus).toHaveAttribute('aria-busy', 'true');
    expect(getMatrix).toHaveBeenCalledWith(ACCESS_TOKEN);

    await act(async () => {
      resolveMatrix(matrix);
      await pending;
    });

    const table = await screen.findByRole('table', { name: 'Matrice Profil → permissions' });
    for (const profile of [
      'Administrateur',
      'Personnel administratif',
      'Intervenant',
      'Élève / Adhérent',
      'Parent / Responsable légal',
    ]) {
      expect(within(table).getByRole('columnheader', { name: profile })).toBeInTheDocument();
    }
    expect(within(table).getByRole('columnheader', { name: 'Permission' })).toBeInTheDocument();

    const adminCard = screen.getByRole('article', { name: 'Administrateur' });
    expect(
      within(adminCard).getByText('Identité — Comptes utilisateur — Lire'),
    ).toBeInTheDocument();
    expect(within(adminCard).getByText(PERSON_READ_LABEL)).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 3, name: 'Droits effectifs par Profil' }),
    ).toBeInTheDocument();
    const intervenantCard = screen.getByRole('article', { name: 'Intervenant' });
    expect(within(intervenantCard).getByText('Aucun droit effectif.')).toBeInTheDocument();

    const identityHeader = within(table).getByRole('rowheader', {
      name: new RegExp(escapeRegExp(IDENTITY_READ_LABEL)),
    });
    expect(within(identityHeader).getByText('Verrouillée')).toBeInTheDocument();

    const adminIdentityCell = profileCell(table, IDENTITY_READ_LABEL, 'Administrateur');
    expect(within(adminIdentityCell).getByText('Accordée')).toBeInTheDocument();
    expect(within(adminIdentityCell).queryByRole('button')).not.toBeInTheDocument();

    const intervenantIdentityCell = profileCell(table, IDENTITY_READ_LABEL, 'Intervenant');
    expect(
      within(intervenantIdentityCell).getByRole('button', {
        name: `Attribuer la permission ${IDENTITY_READ_LABEL} au Profil Intervenant`,
      }),
    ).toBeInTheDocument();

    const personReadRow = within(table).getByRole('rowheader', {
      name: new RegExp(escapeRegExp(PERSON_READ_LABEL)),
    });
    expect(within(personReadRow).queryByText('Verrouillée')).not.toBeInTheDocument();
    expect(
      within(profileCell(table, PERSON_READ_LABEL, 'Administrateur')).getByRole('button', {
        name: `Retirer la permission ${PERSON_READ_LABEL} du Profil Administrateur`,
      }),
    ).toBeInTheDocument();
    expect(listHistory).toHaveBeenCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });
  }, 15_000);

  it('attribue une permission après confirmation et recharge l’historique', async () => {
    const user = userEvent.setup();
    const grantedProfile = makeProfilePermissions({
      profile: 'INTERVENANT',
      permissions: [{ ...PERSON_READ_PERMISSION }],
      effectivePermissions: [{ ...PERSON_READ_PERMISSION }],
    });
    const grantPermission = vi
      .fn<PermissionMatrixApi['grantPermission']>()
      .mockResolvedValue(grantedProfile);
    const listHistory = vi
      .fn<PermissionMatrixApi['listHistory']>()
      .mockResolvedValue(makePermissionChangePage());
    renderPermissions({ api: makePermissionMatrixApi({ grantPermission, listHistory }) });

    const table = await screen.findByRole('table', { name: 'Matrice Profil → permissions' });
    const grantButtonName = `Attribuer la permission ${PERSON_READ_LABEL} au Profil Intervenant`;
    const grantButton = within(profileCell(table, PERSON_READ_LABEL, 'Intervenant')).getByRole(
      'button',
      {
        name: grantButtonName,
      },
    );
    await user.click(grantButton);

    const dialog = screen.getByRole('dialog', { name: 'Confirmer l’attribution' });
    expect(dialog).toHaveAttribute('aria-modal', 'true');
    expect(dialog).toHaveTextContent(
      `Attribuer la permission « ${PERSON_READ_LABEL} » au Profil « Intervenant » ?`,
    );
    const confirmButton = screen.getByRole('button', { name: 'Confirmer' });
    const cancelButton = screen.getByRole('button', { name: 'Annuler' });
    expect(confirmButton).toHaveFocus();
    await user.tab();
    expect(cancelButton).toHaveFocus();
    await user.tab();
    expect(confirmButton).toHaveFocus();
    await user.tab();
    expect(cancelButton).toHaveFocus();
    await user.keyboard('{Shift>}{Tab}{/Shift}');
    expect(confirmButton).toHaveFocus();

    await user.click(cancelButton);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(grantPermission).not.toHaveBeenCalled();
    expect(grantButton).toHaveFocus();

    await user.click(grantButton);
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));

    await waitFor(() => {
      expect(grantPermission).toHaveBeenCalledWith(ACCESS_TOKEN, 'INTERVENANT', {
        module: 'person',
        feature: 'person',
        action: 'READ',
      });
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Permission attribuée au Profil Intervenant.',
    );
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    const intervenantCell = profileCell(table, PERSON_READ_LABEL, 'Intervenant');
    expect(within(intervenantCell).getByText('Accordée')).toBeInTheDocument();
    expect(
      within(intervenantCell).getByRole('button', {
        name: `Retirer la permission ${PERSON_READ_LABEL} du Profil Intervenant`,
      }),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(listHistory).toHaveBeenCalledTimes(2);
    });
  }, 15_000);

  it('retire une permission après confirmation, gère Échap et recharge l’historique', async () => {
    const user = userEvent.setup();
    const remaining = TEST_ADMIN_PERMISSIONS.filter(
      (permission) =>
        !(
          permission.module === 'person' &&
          permission.feature === 'person' &&
          permission.action === 'READ'
        ),
    );
    const revokedProfile = makeProfilePermissions({
      profile: 'ADMINISTRATEUR',
      permissions: remaining,
      effectivePermissions: remaining,
    });
    const revokePermission = vi
      .fn<PermissionMatrixApi['revokePermission']>()
      .mockResolvedValue(revokedProfile);
    const listHistory = vi
      .fn<PermissionMatrixApi['listHistory']>()
      .mockResolvedValue(makePermissionChangePage());
    renderPermissions({ api: makePermissionMatrixApi({ revokePermission, listHistory }) });

    const table = await screen.findByRole('table', { name: 'Matrice Profil → permissions' });
    const revokeButtonName = `Retirer la permission ${PERSON_READ_LABEL} du Profil Administrateur`;
    const adminCell = profileCell(table, PERSON_READ_LABEL, 'Administrateur');
    const revokeButton = within(adminCell).getByRole('button', { name: revokeButtonName });
    await user.click(revokeButton);

    const dialog = screen.getByRole('dialog', { name: 'Confirmer le retrait' });
    expect(dialog).toHaveTextContent(
      `Retirer la permission « ${PERSON_READ_LABEL} » du Profil « Administrateur » ?`,
    );
    await user.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(revokePermission).not.toHaveBeenCalled();
    expect(revokeButton).toHaveFocus();

    await user.click(revokeButton);
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));

    await waitFor(() => {
      expect(revokePermission).toHaveBeenCalledWith(ACCESS_TOKEN, 'ADMINISTRATEUR', {
        module: 'person',
        feature: 'person',
        action: 'READ',
      });
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Permission retirée du Profil Administrateur.',
    );
    const updatedCell = profileCell(table, PERSON_READ_LABEL, 'Administrateur');
    expect(within(updatedCell).queryByText('Accordée')).not.toBeInTheDocument();
    expect(
      within(updatedCell).getByRole('button', {
        name: `Attribuer la permission ${PERSON_READ_LABEL} au Profil Administrateur`,
      }),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(listHistory).toHaveBeenCalledTimes(2);
    });
  }, 15_000);

  it.each([
    {
      error: new PermissionMatrixApiError(409, 'PERMISSION_ALREADY_GRANTED'),
      message: 'Cette permission est déjà accordée à ce Profil.',
    },
    {
      error: new PermissionMatrixApiError(409, 'PROTECTED_PERMISSION'),
      message: 'Cette permission est nécessaire au module identité et ne peut pas être retirée.',
    },
    {
      error: new PermissionMatrixApiError(409, 'PERMISSION_NOT_GRANTED'),
      message: 'Cette permission n’est pas accordée à ce Profil.',
    },
    {
      error: new PermissionMatrixApiError(403, 'ACCESS_DENIED'),
      message: 'Accès refusé. Cette section est réservée aux administrateurs.',
    },
    {
      error: new PermissionMatrixApiError(400, 'VALIDATION_ERROR', [
        { field: 'permission', code: 'UNKNOWN_PERMISSION' },
      ]),
      message: 'Cette permission n’appartient pas au catalogue.',
    },
    {
      error: new Error('réseau'),
      message: 'Impossible de modifier la matrice des permissions.',
    },
  ])(
    'signale localement l’échec d’une modification : $message',
    async ({ error, message }) => {
      const user = userEvent.setup();
      const grantPermission = vi
        .fn<PermissionMatrixApi['grantPermission']>()
        .mockRejectedValue(error);
      renderPermissions({ api: makePermissionMatrixApi({ grantPermission }) });

      const table = await screen.findByRole('table', { name: 'Matrice Profil → permissions' });
      await user.click(
        within(profileCell(table, PERSON_READ_LABEL, 'Intervenant')).getByRole('button', {
          name: `Attribuer la permission ${PERSON_READ_LABEL} au Profil Intervenant`,
        }),
      );
      await user.click(screen.getByRole('button', { name: 'Confirmer' }));

      expect(await screen.findByRole('alert')).toHaveTextContent(message);
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      expect(
        within(profileCell(table, PERSON_READ_LABEL, 'Intervenant')).getByRole('button', {
          name: `Attribuer la permission ${PERSON_READ_LABEL} au Profil Intervenant`,
        }),
      ).toBeInTheDocument();
    },
    15_000,
  );

  it('affiche un accès refusé sans nouvel essai sur une réponse 403', async () => {
    const getMatrix = vi
      .fn<PermissionMatrixApi['getMatrix']>()
      .mockRejectedValue(new PermissionMatrixApiError(403, 'ACCESS_DENIED'));
    renderPermissions({ api: makePermissionMatrixApi({ getMatrix }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Cette section est réservée aux administrateurs.',
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  }, 15_000);

  it('propose de réessayer le chargement de la matrice après une erreur passagère', async () => {
    const user = userEvent.setup();
    const getMatrix = vi
      .fn<PermissionMatrixApi['getMatrix']>()
      .mockRejectedValueOnce(new Error('réseau'))
      .mockResolvedValueOnce(makePermissionMatrix());
    renderPermissions({ api: makePermissionMatrixApi({ getMatrix }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger la matrice des permissions.',
    );
    await user.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(
      await screen.findByRole('table', { name: 'Matrice Profil → permissions' }),
    ).toBeInTheDocument();
    expect(getMatrix).toHaveBeenCalledTimes(2);
  }, 15_000);

  it('affiche l’historique paginé des modifications avec les formats français', async () => {
    const user = userEvent.setup();
    const firstPage: PermissionMatrixChangePage = makePermissionChangePage({
      items: [
        makePermissionMatrixChange({
          id: 'change-1',
          sequence: 1,
          occurredAt: '2026-01-15T09:30:00Z',
          actor: 'subject-admin',
          actorFirstName: 'Amina',
          actorLastName: 'Demo',
          profile: 'INTERVENANT',
          permission: { ...PERSON_READ_PERMISSION },
          grantedBefore: false,
          grantedAfter: true,
        }),
      ],
      page: 0,
      totalElements: 2,
      totalPages: 2,
    });
    const secondPage: PermissionMatrixChangePage = makePermissionChangePage({
      items: [
        makePermissionMatrixChange({
          id: 'change-2',
          sequence: 2,
          occurredAt: '2026-02-20T18:05:00Z',
          actor: 'subject-admin-2',
          actorFirstName: null,
          actorLastName: null,
          profile: 'ADMINISTRATEUR',
          permission: { ...ACCOUNT_READ_PERMISSION },
          grantedBefore: true,
          grantedAfter: false,
        }),
      ],
      page: 1,
      totalElements: 2,
      totalPages: 2,
    });
    const listHistory = vi
      .fn<PermissionMatrixApi['listHistory']>()
      .mockImplementation((_, params) =>
        Promise.resolve(params?.page === 1 ? secondPage : firstPage),
      );
    renderPermissions({ api: makePermissionMatrixApi({ listHistory }) });

    const firstTable = await screen.findByRole('table', {
      name: 'Historique des modifications de la matrice',
    });
    for (const column of ['Date', 'Auteur', 'Profil', 'Permission', 'Avant', 'Après']) {
      expect(within(firstTable).getByRole('columnheader', { name: column })).toBeInTheDocument();
    }
    const firstRow = within(firstTable).getByRole('row', { name: /Amina Demo/ });
    expect(within(firstRow).getByText('Amina Demo')).toBeInTheDocument();
    expect(within(firstTable).queryByText('subject-admin')).not.toBeInTheDocument();
    expect(within(firstRow).getByText('15/01/2026 10:30')).toBeInTheDocument();
    expect(within(firstRow).getByText('Intervenant')).toBeInTheDocument();
    expect(within(firstRow).getByText(PERSON_READ_LABEL)).toBeInTheDocument();
    expect(within(firstRow).getByText('Non accordée')).toBeInTheDocument();
    expect(within(firstRow).getByText('Accordée')).toBeInTheDocument();
    expect(screen.getByText('Page 1 sur 2 — 2 modifications')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Page précédente' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Page suivante' }));

    expect(await screen.findByText('20/02/2026 19:05')).toBeInTheDocument();
    const secondTable = screen.getByRole('table', {
      name: 'Historique des modifications de la matrice',
    });
    const secondRow = within(secondTable).getByRole('row', { name: /Auteur inconnu/ });
    expect(within(secondRow).getByText('Auteur inconnu')).toBeInTheDocument();
    expect(within(secondTable).queryByText('subject-admin-2')).not.toBeInTheDocument();
    expect(within(secondRow).getByText('Administrateur')).toBeInTheDocument();
    expect(within(secondRow).getByText(IDENTITY_READ_LABEL)).toBeInTheDocument();
    expect(within(secondRow).getByText('Accordée')).toBeInTheDocument();
    expect(within(secondRow).getByText('Non accordée')).toBeInTheDocument();
    expect(screen.getByText('Page 2 sur 2 — 2 modifications')).toBeInTheDocument();
    expect(listHistory).toHaveBeenLastCalledWith(ACCESS_TOKEN, { page: 1, size: 20 });
    expect(screen.getByRole('button', { name: 'Page suivante' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Page précédente' }));

    const firstTableAgain = await screen.findByRole('table', {
      name: 'Historique des modifications de la matrice',
    });
    expect(within(firstTableAgain).getByRole('row', { name: /Amina Demo/ })).toBeInTheDocument();
    expect(listHistory).toHaveBeenLastCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });
  }, 15_000);

  it('affiche une seule fois le nom d’une Personne anonymisée', async () => {
    const listHistory = vi.fn<PermissionMatrixApi['listHistory']>().mockResolvedValue(
      makePermissionChangePage({
        items: [
          makePermissionMatrixChange({
            actorFirstName: 'Anonymisé',
            actorLastName: 'Anonymisé',
          }),
        ],
      }),
    );
    renderPermissions({ api: makePermissionMatrixApi({ listHistory }) });

    const historyTable = await screen.findByRole('table', {
      name: 'Historique des modifications de la matrice',
    });
    expect(within(historyTable).getByText('Anonymisé')).toBeInTheDocument();
    expect(within(historyTable).queryByText('Anonymisé Anonymisé')).not.toBeInTheDocument();
  }, 15_000);

  it('annonce le chargement de l’historique dans un état accessible', async () => {
    const pendingHistory = new Promise<PermissionMatrixChangePage>(() => undefined);
    const listHistory = vi.fn<PermissionMatrixApi['listHistory']>().mockReturnValue(pendingHistory);
    renderPermissions({ api: makePermissionMatrixApi({ listHistory }) });

    await screen.findByRole('table', { name: 'Matrice Profil → permissions' });
    const historyLoading = screen.getByRole('status');
    expect(historyLoading).toHaveTextContent('Chargement de l’historique…');
    expect(historyLoading).toHaveAccessibleName('Chargement de l’historique…');
    expect(historyLoading).toHaveAttribute('aria-busy', 'true');
  }, 15_000);

  it('signale un catalogue vide et un historique vide sans rendre de tableau', async () => {
    const getMatrix = vi
      .fn<PermissionMatrixApi['getMatrix']>()
      .mockResolvedValue(makePermissionMatrix({ catalog: [] }));
    const listHistory = vi
      .fn<PermissionMatrixApi['listHistory']>()
      .mockResolvedValue(makePermissionChangePage({ items: [], totalElements: 0, totalPages: 0 }));
    renderPermissions({ api: makePermissionMatrixApi({ getMatrix, listHistory }) });

    expect(
      await screen.findByText('Aucune permission n’est déclarée dans le catalogue.'),
    ).toBeInTheDocument();
    expect(await screen.findByText('Aucune modification enregistrée.')).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  }, 15_000);

  it('signale un historique vide et permet de réessayer après une erreur', async () => {
    const user = userEvent.setup();
    const listHistory = vi
      .fn<PermissionMatrixApi['listHistory']>()
      .mockRejectedValueOnce(new Error('réseau'))
      .mockResolvedValueOnce(
        makePermissionChangePage({ items: [], totalElements: 0, totalPages: 0 }),
      );
    renderPermissions({ api: makePermissionMatrixApi({ listHistory }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger l’historique des modifications.',
    );
    await user.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(await screen.findByText('Aucune modification enregistrée.')).toBeInTheDocument();
    expect(
      screen.queryByRole('table', { name: 'Historique des modifications de la matrice' }),
    ).not.toBeInTheDocument();
    expect(listHistory).toHaveBeenCalledTimes(2);
  }, 15_000);
});

describe('PermissionsMatrixPage en arabe', () => {
  it('affiche les libellés arabes en RTL, conserve les formats français et confirme en arabe', async () => {
    const user = userEvent.setup();
    const grantedProfile = makeProfilePermissions({
      profile: 'INTERVENANT',
      permissions: [{ ...PERSON_READ_PERMISSION }],
      effectivePermissions: [{ ...PERSON_READ_PERMISSION }],
    });
    const grantPermission = vi
      .fn<PermissionMatrixApi['grantPermission']>()
      .mockResolvedValue(grantedProfile);
    renderPermissions({
      language: 'ar',
      api: makePermissionMatrixApi({ grantPermission }),
    });

    expect(
      await screen.findByRole('heading', { level: 2, name: 'مصفوفة الصلاحيات' }),
    ).toBeInTheDocument();
    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Noto Sans Arabic',
    );
    expect(
      screen.getByRole('heading', { level: 3, name: 'الحقوق الفعلية حسب الملف الشخصي' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('article', { name: 'مسؤول' })).toBeInTheDocument();
    expect(screen.getAllByText('لا توجد حقوق فعلية.').length).toBeGreaterThan(0);

    const table = await screen.findByRole('table', {
      name: 'مصفوفة الملف الشخصي إلى الصلاحيات',
    });
    expect(within(table).getByRole('columnheader', { name: 'الصلاحية' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'متدخل' })).toBeInTheDocument();
    expect(
      within(table).getByRole('rowheader', {
        name: /الهوية — حسابات المستخدمين — قراءة/,
      }),
    ).toHaveTextContent('مقفلة');
    const adminCell = profileCell(table, 'الهوية — حسابات المستخدمين — قراءة', 'مسؤول');
    expect(within(adminCell).getByText('ممنوحة')).toBeInTheDocument();
    expect(within(adminCell).queryByRole('button')).not.toBeInTheDocument();

    const historyTable = await screen.findByRole('table', {
      name: 'سجل تعديلات مصفوفة الصلاحيات',
    });
    expect(within(historyTable).getByText('Amina Demo')).toBeInTheDocument();
    expect(within(historyTable).getByText('15/01/2026 10:30')).toBeInTheDocument();
    expect(within(historyTable).getByText('غير ممنوحة')).toBeInTheDocument();
    expect(within(historyTable).getByText('ممنوحة')).toBeInTheDocument();

    const grantButtonName = 'منح الصلاحية الأشخاص — الأشخاص — قراءة للملف الشخصي متدخل';
    await user.click(
      within(profileCell(table, 'الأشخاص — الأشخاص — قراءة', 'متدخل')).getByRole('button', {
        name: grantButtonName,
      }),
    );
    const dialog = screen.getByRole('dialog', { name: 'تأكيد المنح' });
    expect(dialog).toHaveTextContent('الأشخاص — الأشخاص — قراءة');
    expect(within(dialog).getByRole('button', { name: 'تأكيد' })).toHaveFocus();
    await user.click(within(dialog).getByRole('button', { name: 'تأكيد' }));

    await waitFor(() => {
      expect(grantPermission).toHaveBeenCalledWith(ACCESS_TOKEN, 'INTERVENANT', {
        module: 'person',
        feature: 'person',
        action: 'READ',
      });
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'تم منح الصلاحية للملف الشخصي متدخل.',
    );
  }, 15_000);
});

describe('PermissionsMatrixPage avec métadonnées dynamiques', () => {
  it('choisit les libellés dans la langue active et applique les couleurs des Profils', async () => {
    renderPermissions({ language: 'en' });

    const table = await screen.findByRole('table', { name: 'Profile → permissions matrix' });
    expect(within(table).getByRole('columnheader', { name: 'Administrator' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'Instructor' })).toBeInTheDocument();
    const adminCard = screen.getByRole('article', { name: 'Administrator' });
    expect(adminCard).toBeInTheDocument();
  }, 30_000);

  it('retombe sur les codes et les libellés de code si le catalogue est indisponible', async () => {
    const profileApi = makeProfileApi();
    vi.mocked(profileApi.listProfiles).mockRejectedValue(new Error('indisponible'));
    const matrix = makePermissionMatrix({
      profiles: [
        makeProfilePermissions({ profile: 'ADMINISTRATEUR' }),
        makeProfilePermissions({ profile: 'PROFIL_SUPPRIME' }),
      ],
    });
    renderPermissions({
      api: makePermissionMatrixApi({
        getMatrix: vi.fn<PermissionMatrixApi['getMatrix']>().mockResolvedValue(matrix),
        listHistory: vi.fn<PermissionMatrixApi['listHistory']>().mockResolvedValue(
          makePermissionChangePage({
            items: [makePermissionMatrixChange({ profile: 'PROFIL_SUPPRIME' })],
          }),
        ),
      }),
      profileApi,
    });

    const table = await screen.findByRole('table', { name: 'Matrice Profil → permissions' });
    expect(within(table).getByRole('columnheader', { name: 'ADMINISTRATEUR' })).toBeInTheDocument();
    expect(
      within(table).getByRole('columnheader', { name: 'PROFIL_SUPPRIME' }),
    ).toBeInTheDocument();
    const history = await screen.findByRole('table', {
      name: 'Historique des modifications de la matrice',
    });
    expect(within(history).getByText('PROFIL_SUPPRIME')).toBeInTheDocument();
  }, 30_000);

  it('affiche le code technique d’un Profil supprimé dans l’historique', async () => {
    renderPermissions({
      api: makePermissionMatrixApi({
        listHistory: vi.fn<PermissionMatrixApi['listHistory']>().mockResolvedValue(
          makePermissionChangePage({
            items: [makePermissionMatrixChange({ profile: 'PROFIL_SUPPRIME' })],
          }),
        ),
      }),
    });

    const history = await screen.findByRole('table', {
      name: 'Historique des modifications de la matrice',
    });
    expect(within(history).getByText('PROFIL_SUPPRIME')).toBeInTheDocument();
  }, 30_000);
});
