import { describe, expect, it, vi } from 'vitest';
import type { FetchLike } from './config';
import {
  DEFAULT_HISTORY_PAGE_SIZE,
  HttpPermissionMatrixApi,
  PermissionMatrixApiError,
  parsePermission,
  parsePermissionMatrix,
  parsePermissionMatrixChange,
  parsePermissionMatrixChangePage,
  parseProfilePermissions,
} from './permissions';

const IDENTITY_READ = {
  module: 'identity',
  feature: 'account',
  action: 'READ',
  removable: false,
};

const PERSON_READ = {
  module: 'person',
  feature: 'person',
  action: 'READ',
  removable: true,
};

const PROFILE_PERMISSIONS = {
  profile: 'ADMINISTRATEUR',
  permissions: [IDENTITY_READ, PERSON_READ],
  effectivePermissions: [IDENTITY_READ, PERSON_READ],
};

const MATRIX = {
  profiles: [
    PROFILE_PERMISSIONS,
    {
      profile: 'INTERVENANT',
      permissions: [],
      effectivePermissions: [],
    },
  ],
  catalog: [IDENTITY_READ, PERSON_READ],
};

const CHANGE = {
  id: '00000000-0000-0000-0000-000000000001',
  sequence: 1,
  occurredAt: '2026-01-15T09:30:00Z',
  actor: 'subject-admin',
  actorFirstName: 'Marie',
  actorLastName: 'Dupont',
  personPseudonym: 'pseudonyme',
  profile: 'INTERVENANT',
  permission: PERSON_READ,
  grantedBefore: false,
  grantedAfter: true,
};

const CHANGE_PAGE = {
  items: [CHANGE],
  page: 0,
  size: 20,
  totalElements: 1,
  totalPages: 1,
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('parsePermission', () => {
  it('lit une permission valide du catalogue', () => {
    expect(parsePermission(PERSON_READ)).toEqual(PERSON_READ);
  });

  it('rejette une permission mal formée, action ou removable invalide', () => {
    expect(() => parsePermission(null)).toThrow(PermissionMatrixApiError);
    expect(() => parsePermission({ ...PERSON_READ, module: 3 })).toThrow(PermissionMatrixApiError);
    expect(() => parsePermission({ ...PERSON_READ, feature: undefined })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() => parsePermission({ ...PERSON_READ, action: 'INCONNUE' })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() => parsePermission({ ...PERSON_READ, removable: 'oui' })).toThrow(
      PermissionMatrixApiError,
    );
  });
});

describe('parseProfilePermissions et parsePermissionMatrix', () => {
  it('lit les permissions d’un Profil et la matrice complète', () => {
    expect(parseProfilePermissions(PROFILE_PERMISSIONS)).toEqual(PROFILE_PERMISSIONS);
    expect(parsePermissionMatrix(MATRIX)).toEqual(MATRIX);
  });

  it('rejette un Profil inconnu et les listes invalides', () => {
    expect(
      parseProfilePermissions({ ...PROFILE_PERMISSIONS, profile: 'PROFIL_PERSONNALISE' }).profile,
    ).toBe('PROFIL_PERSONNALISE');
    expect(() => parseProfilePermissions({ ...PROFILE_PERMISSIONS, profile: '' })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() =>
      parseProfilePermissions({ ...PROFILE_PERMISSIONS, permissions: 'aucune' }),
    ).toThrow(PermissionMatrixApiError);
    expect(() =>
      parseProfilePermissions({ ...PROFILE_PERMISSIONS, effectivePermissions: [null] }),
    ).toThrow(PermissionMatrixApiError);
    expect(() => parsePermissionMatrix({ ...MATRIX, profiles: {} })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() =>
      parsePermissionMatrix({ ...MATRIX, catalog: [{ ...PERSON_READ, action: 1 }] }),
    ).toThrow(PermissionMatrixApiError);
  });
});

describe('parsePermissionMatrixChange et sa page', () => {
  it('lit une modification historisée et une page valide', () => {
    expect(parsePermissionMatrixChange(CHANGE)).toEqual(CHANGE);
    expect(
      parsePermissionMatrixChange({ ...CHANGE, actorFirstName: null, actorLastName: null }),
    ).toEqual({ ...CHANGE, actorFirstName: null, actorLastName: null });
    expect(parsePermissionMatrixChangePage(CHANGE_PAGE)).toEqual(CHANGE_PAGE);
  });

  it('rejette les champs invalides et les bornes de pagination négatives', () => {
    expect(() => parsePermissionMatrixChange({ ...CHANGE, sequence: -1 })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() => parsePermissionMatrixChange({ ...CHANGE, sequence: 0 })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() => parsePermissionMatrixChange({ ...CHANGE, actorFirstName: 42 })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() => parsePermissionMatrixChange({ ...CHANGE, actorLastName: 42 })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() => parsePermissionMatrixChange({ ...CHANGE, grantedAfter: 'oui' })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() => parsePermissionMatrixChange({ ...CHANGE, permission: '' })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() => parsePermissionMatrixChangePage({ ...CHANGE_PAGE, items: 'non' })).toThrow(
      PermissionMatrixApiError,
    );
    expect(() => parsePermissionMatrixChangePage({ ...CHANGE_PAGE, page: -1 })).toThrow(
      PermissionMatrixApiError,
    );
  });
});

describe('HttpPermissionMatrixApi', () => {
  it('consulte la matrice avec le jeton d’accès', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(MATRIX));
    const api = new HttpPermissionMatrixApi('http://api.example.test/', fetchImpl);

    await expect(api.getMatrix('jeton-123')).resolves.toEqual(MATRIX);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/permission-matrix', {
      method: 'GET',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('consulte les droits effectifs d’un Profil', async () => {
    const effective = {
      profile: 'ADMINISTRATEUR',
      effectivePermissions: [IDENTITY_READ],
    };
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(effective));
    const api = new HttpPermissionMatrixApi('http://api.example.test', fetchImpl);

    await expect(api.getEffectivePermissions('jeton-123', 'ADMINISTRATEUR')).resolves.toEqual(
      effective,
    );
    expect(fetchImpl).toHaveBeenCalledWith(
      'http://api.example.test/api/v1/permission-matrix/profiles/ADMINISTRATEUR/effective-permissions',
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('attribue une permission à un Profil en envoyant le JSON', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(PROFILE_PERMISSIONS, 201));
    const api = new HttpPermissionMatrixApi('http://api.example.test', fetchImpl);

    await expect(
      api.grantPermission('jeton-123', 'INTERVENANT', {
        module: 'person',
        feature: 'person',
        action: 'READ',
      }),
    ).resolves.toEqual(PROFILE_PERMISSIONS);
    expect(fetchImpl).toHaveBeenCalledWith(
      'http://api.example.test/api/v1/permission-matrix/profiles/INTERVENANT/permissions',
      {
        method: 'POST',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({ module: 'person', feature: 'person', action: 'READ' }),
      },
    );
  });

  it('retire une permission en encodant les segments du chemin', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(PROFILE_PERMISSIONS));
    const api = new HttpPermissionMatrixApi('http://api.example.test', fetchImpl);

    await expect(
      api.revokePermission('jeton-123', 'INTERVENANT', {
        module: 'a/b',
        feature: 'c d',
        action: 'READ',
      }),
    ).resolves.toEqual(PROFILE_PERMISSIONS);
    expect(fetchImpl).toHaveBeenCalledWith(
      'http://api.example.test/api/v1/permission-matrix/profiles/INTERVENANT/permissions/a%2Fb/c%20d/READ',
      {
        method: 'DELETE',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('consulte l’historique paginé avec les paramètres par défaut ou explicites', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockImplementation(() => Promise.resolve(jsonResponse(CHANGE_PAGE)));
    const api = new HttpPermissionMatrixApi('http://api.example.test', fetchImpl);

    await expect(api.listHistory('jeton-123')).resolves.toEqual(CHANGE_PAGE);
    expect(fetchImpl).toHaveBeenNthCalledWith(
      1,
      `http://api.example.test/api/v1/permission-matrix/history?page=0&size=${String(DEFAULT_HISTORY_PAGE_SIZE)}`,
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );

    await api.listHistory('jeton-123', { page: 2, size: 50 });
    expect(fetchImpl).toHaveBeenNthCalledWith(
      2,
      'http://api.example.test/api/v1/permission-matrix/history?page=2&size=50',
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('expose le code et les détails d’une erreur structurée de l’API', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(
      jsonResponse(
        {
          code: 'VALIDATION_ERROR',
          message: 'La requête contient des champs invalides.',
          details: [{ field: 'permission', code: 'UNKNOWN_PERMISSION' }],
        },
        400,
      ),
    );
    const api = new HttpPermissionMatrixApi('http://api.example.test', fetchImpl);

    await expect(
      api.grantPermission('jeton-123', 'INTERVENANT', {
        module: 'person',
        feature: 'person',
        action: 'VALIDATE',
      }),
    ).rejects.toMatchObject({
      name: 'PermissionMatrixApiError',
      status: 400,
      code: 'VALIDATION_ERROR',
      details: [{ field: 'permission', code: 'UNKNOWN_PERMISSION' }],
      message: 'La requête contient des champs invalides.',
    });
  });

  it('signale une erreur sans corps JSON avec le statut seul', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(
      new Response('', {
        status: 409,
        statusText: 'Conflict',
      }),
    );
    const api = new HttpPermissionMatrixApi('http://api.example.test', fetchImpl);

    await expect(api.getMatrix('jeton-123')).rejects.toMatchObject({
      name: 'PermissionMatrixApiError',
      status: 409,
      code: null,
      details: [],
    });
  });
});
